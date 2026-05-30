import os
import sys
import json
import logging
from pythonjsonlogger import jsonlogger

sys.path.insert(0, os.path.join(os.path.dirname(__file__), 'src'))

from kafka_producer import HighConcurrencyOrderProducer


def setup_logging():
    logger = logging.getLogger()
    logger.setLevel(logging.INFO)

    handler = logging.StreamHandler(sys.stdout)
    formatter = jsonlogger.JsonFormatter(
        '%(asctime)s %(levelname)s %(name)s %(message)s'
    )
    handler.setFormatter(formatter)
    logger.addHandler(handler)


def load_config():
    config_path = os.path.join(os.path.dirname(__file__), '..', 'config.json')
    with open(config_path, 'r', encoding='utf-8') as f:
        return json.load(f)


def main():
    setup_logging()
    config = load_config()

    producer_config = config.get('producer', {})
    kafka_config = config.get('kafka', {})

    producer = HighConcurrencyOrderProducer(
        bootstrap_servers=kafka_config['bootstrapServers'],
        topic=kafka_config['topic'],
        num_partitions=kafka_config['numPartitions'],
        replication_factor=kafka_config['replicationFactor'],
        orders_per_second=producer_config.get('ordersPerSecond', 50000),
        num_threads=producer_config.get('numThreads', 20),
        batch_size=producer_config.get('batchSize', 200),
        linger_ms=producer_config.get('lingerMs', 10),
        buffer_memory_bytes=producer_config.get('bufferMemoryBytes', 67108864)
    )

    try:
        producer.start(duration_minutes=producer_config.get('durationMinutes', 60))
    except KeyboardInterrupt:
        logging.info("Program interrupted by user")
    except Exception as e:
        logging.error(f"Fatal error: {e}", exc_info=True)
        sys.exit(1)


if __name__ == '__main__':
    main()
