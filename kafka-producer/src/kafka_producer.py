import json
import time
import threading
import logging
from typing import List
from collections import deque
from kafka import KafkaProducer
from kafka.admin import KafkaAdminClient, NewTopic
from kafka.errors import TopicAlreadyExistsError, NoBrokersAvailable

from order_generator import OrderGenerator

logger = logging.getLogger(__name__)


class HighConcurrencyOrderProducer:
    def __init__(
        self,
        bootstrap_servers: str,
        topic: str,
        num_partitions: int = 24,
        replication_factor: int = 1,
        orders_per_second: int = 50000,
        num_threads: int = 20,
        batch_size: int = 200,
        linger_ms: int = 10,
        buffer_memory_bytes: int = 67108864
    ):
        self.bootstrap_servers = bootstrap_servers
        self.topic = topic
        self.num_partitions = num_partitions
        self.replication_factor = replication_factor
        self.orders_per_second = orders_per_second
        self.num_threads = num_threads
        self.batch_size = batch_size
        self._stop_event = threading.Event()
        self._order_count = 0
        self._count_lock = threading.Lock()
        self._error_count = 0
        self._generator = OrderGenerator()

        self._init_producer(linger_ms, buffer_memory_bytes)

    def _init_producer(self, linger_ms: int, buffer_memory_bytes: int):
        retry_count = 0
        while retry_count < 10:
            try:
                self.producer = KafkaProducer(
                    bootstrap_servers=self.bootstrap_servers,
                    value_serializer=lambda v: json.dumps(v, ensure_ascii=False).encode('utf-8'),
                    key_serializer=lambda k: str(k).encode('utf-8'),
                    acks=1,
                    batch_size=65536,
                    linger_ms=linger_ms,
                    compression_type='lz4',
                    max_in_flight_requests_per_connection=10,
                    request_timeout_ms=30000,
                    retries=5,
                    retry_backoff_ms=50,
                    max_block_ms=60000,
                    buffer_memory=buffer_memory_bytes,
                    send_buffer_bytes=131072,
                    receive_buffer_bytes=131072,
                    max_request_size=10485760,
                    metadata_max_age_ms=300000,
                    connections_max_idle_ms=540000,
                    reconnect_backoff_ms=50,
                    reconnect_backoff_max_ms=10000
                )
                logger.info("Kafka producer connected successfully (optimized for 50K QPS)")
                break
            except NoBrokersAvailable:
                retry_count += 1
                logger.warning(f"Kafka broker not available, retrying... ({retry_count}/10)")
                time.sleep(3)
        else:
            raise Exception("Failed to connect to Kafka after 10 retries")

    def create_topic(self):
        try:
            admin_client = KafkaAdminClient(bootstrap_servers=self.bootstrap_servers)
            topic = NewTopic(
                name=self.topic,
                num_partitions=self.num_partitions,
                replication_factor=self.replication_factor
            )
            admin_client.create_topics(new_topics=[topic], validate_only=False)
            logger.info(f"Topic {self.topic} created with {self.num_partitions} partitions")
        except TopicAlreadyExistsError:
            logger.info(f"Topic {self.topic} already exists")
        except Exception as e:
            logger.error(f"Error creating topic: {e}")

    def _send_batch(self, orders: list):
        try:
            for order_dict in orders:
                key = order_dict['order_id']
                self.producer.send(
                    self.topic,
                    value=order_dict,
                    key=key,
                    partition=hash(key) % self.num_partitions
                )
            with self._count_lock:
                self._order_count += len(orders)
        except Exception as e:
            with self._count_lock:
                self._error_count += len(orders)
            logger.error(f"Error sending batch: {e}")

    def _worker_thread(self, thread_id: int, orders_per_thread: int, duration_seconds: int):
        logger.info(f"Worker thread {thread_id} started, target: {orders_per_thread} orders/s")

        batch_interval = 1.0
        batches_per_second = max(1, orders_per_thread // self.batch_size)
        interval = batch_interval / batches_per_second

        start_time = time.time()
        last_log_time = start_time
        local_buffer = []

        while not self._stop_event.is_set() and (time.time() - start_time) < duration_seconds:
            cycle_start = time.time()

            for _ in range(self.batch_size):
                if self._stop_event.is_set():
                    break
                order = self._generator.generate_order()
                local_buffer.append(order.__dict__)

            if local_buffer:
                self._send_batch(local_buffer)
                local_buffer = []

            elapsed = time.time() - cycle_start
            sleep_time = max(0, interval - elapsed)
            if sleep_time > 0:
                time.sleep(sleep_time)

            if time.time() - last_log_time >= 5:
                with self._count_lock:
                    elapsed_total = time.time() - start_time
                    current_qps = self._order_count / elapsed_total if elapsed_total > 0 else 0
                    logger.info(
                        f"Thread {thread_id}: Total={self._order_count}, "
                        f"Errors={self._error_count}, "
                        f"QPS={current_qps:.0f}"
                    )
                last_log_time = time.time()

        if local_buffer:
            self._send_batch(local_buffer)

        logger.info(f"Worker thread {thread_id} stopped")

    def start(self, duration_minutes: int = 60):
        self.create_topic()

        duration_seconds = duration_minutes * 60
        orders_per_thread = max(1, self.orders_per_second // self.num_threads)

        logger.info(f"Starting producer with {self.num_threads} threads (optimized)")
        logger.info(f"Target throughput: {self.orders_per_second} orders/second")
        logger.info(f"Each thread: {orders_per_thread} orders/second")
        logger.info(f"Batch size: {self.batch_size}")
        logger.info(f"Kafka partitions: {self.num_partitions}")
        logger.info(f"Duration: {duration_minutes} minutes")

        threads = []
        for i in range(self.num_threads):
            thread_orders = orders_per_thread
            if i == 0:
                thread_orders += self.orders_per_second % self.num_threads

            t = threading.Thread(
                target=self._worker_thread,
                args=(i, thread_orders, duration_seconds)
            )
            t.daemon = True
            t.start()
            threads.append(t)

        try:
            for t in threads:
                t.join()
        except KeyboardInterrupt:
            logger.info("Received stop signal, shutting down...")
            self.stop()

        self.producer.flush(timeout=60)
        logger.info(f"Production complete. Total={self._order_count}, Errors={self._error_count}")

    def stop(self):
        self._stop_event.set()
        logger.info("Stop signal sent to all threads")
