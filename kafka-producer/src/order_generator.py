import json
import random
import time
import hashlib
import uuid
from dataclasses import dataclass, asdict, field
from typing import List, Dict, Optional
from faker import Faker

fake = Faker('zh_CN')

PROVINCES = [
    "北京", "上海", "广东", "江苏", "浙江", "山东", "四川", "河南",
    "湖北", "湖南", "河北", "福建", "安徽", "辽宁", "陕西", "重庆",
    "天津", "江西", "广西", "云南", "山西", "贵州", "黑龙江", "吉林",
    "甘肃", "内蒙古", "新疆", "海南", "宁夏", "青海", "西藏"
]

CATEGORIES = [
    "手机数码", "电脑办公", "家用电器", "服装鞋包", "美妆个护",
    "食品饮料", "母婴玩具", "家居家装", "运动户外", "图书音像"
]

PAY_METHODS = ["alipay", "wechat", "unionpay", "credit"]

DEVICE_TYPES = ["ios", "android", "web", "mini_program"]

BROWSERS = ["Chrome", "Safari", "WeChat", "Alipay", "Firefox", "Edge"]

CATEGORY_PRICE_RANGES = {
    "手机数码": (1000, 8000),
    "电脑办公": (2000, 15000),
    "家用电器": (500, 10000),
    "服装鞋包": (50, 2000),
    "美妆个护": (30, 1000),
    "食品饮料": (10, 500),
    "母婴玩具": (20, 3000),
    "家居家装": (100, 8000),
    "运动户外": (50, 5000),
    "图书音像": (10, 500)
}

CITY_MAP = {
    "北京": ["北京"], "上海": ["上海"],
    "广东": ["广州", "深圳", "东莞", "佛山"],
    "江苏": ["南京", "苏州", "无锡", "常州"],
    "浙江": ["杭州", "宁波", "温州", "绍兴"],
    "山东": ["济南", "青岛", "烟台", "潍坊"],
    "四川": ["成都", "绵阳", "德阳", "宜宾"],
    "河南": ["郑州", "洛阳", "南阳", "许昌"],
    "湖北": ["武汉", "宜昌", "襄阳", "荆州"],
    "湖南": ["长沙", "株洲", "湘潭", "衡阳"],
    "河北": ["石家庄", "唐山", "秦皇岛", "邯郸"],
    "福建": ["福州", "厦门", "泉州", "漳州"],
    "安徽": ["合肥", "芜湖", "蚌埠", "淮南"],
    "辽宁": ["沈阳", "大连", "鞍山", "抚顺"],
    "陕西": ["西安", "咸阳", "宝鸡", "渭南"],
    "重庆": ["重庆"], "天津": ["天津"],
    "江西": ["南昌", "赣州", "九江", "宜春"],
    "广西": ["南宁", "柳州", "桂林", "梧州"],
    "云南": ["昆明", "大理", "丽江", "曲靖"],
    "山西": ["太原", "大同", "阳泉", "长治"],
    "贵州": ["贵阳", "遵义", "安顺", "六盘水"],
    "黑龙江": ["哈尔滨", "齐齐哈尔", "大庆", "牡丹江"],
    "吉林": ["长春", "吉林", "四平", "延边"],
    "甘肃": ["兰州", "天水", "白银", "酒泉"],
    "内蒙古": ["呼和浩特", "包头", "鄂尔多斯", "赤峰"],
    "新疆": ["乌鲁木齐", "昌吉", "石河子", "伊犁"],
    "海南": ["海口", "三亚", "儋州", "琼海"],
    "宁夏": ["银川", "石嘴山", "吴忠", "固原"],
    "青海": ["西宁", "海东", "格尔木", "玉树"],
    "西藏": ["拉萨", "日喀则", "昌都", "林芝"]
}


@dataclass
class DeviceFingerprint:
    device_id: str
    device_type: str
    os_version: str
    app_version: str
    browser: str
    screen_resolution: str
    language: str = "zh-CN"
    timezone: int = 8


@dataclass
class Order:
    order_id: str
    user_id: int
    product_id: int
    category: str
    product_name: str
    price: float
    quantity: int
    amount: float
    province: str
    city: str
    status: str
    pay_method: str
    create_time: int
    pay_time: int
    is_valid: bool = True
    ip: str = ""
    device_fingerprint: DeviceFingerprint = None
    register_days: int = 0
    history_order_count: int = 0
    pay_interval_ms: int = 0
    user_level: int = 1

    def to_dict(self) -> Dict:
        data = asdict(self)
        if self.device_fingerprint:
            data["device_fingerprint"] = asdict(self.device_fingerprint)
        return data


class FraudPatternPool:
    def __init__(self):
        self.fraud_ips = [f"192.168.{random.randint(1, 10)}.{random.randint(1, 254)}" for _ in range(20)]
        self.fraud_device_ids = [self._gen_device_id() for _ in range(15)]
        self.fraud_user_ids = [random.randint(900000, 999999) for _ in range(30)]

    def _gen_device_id(self) -> str:
        return hashlib.md5(str(uuid.uuid4()).encode()).hexdigest()[:16]


class OrderGenerator:
    def __init__(self, anomaly_rate: float = 0.05, fraud_rate: float = 0.03):
        self.anomaly_rate = anomaly_rate
        self.fraud_rate = fraud_rate
        self._order_counter = 0
        self._user_counter = 0
        self._last_pay_times: Dict[int, int] = {}
        self._fraud_pool = FraudPatternPool()

    def _generate_device_fingerprint(self, is_fraud: bool = False) -> DeviceFingerprint:
        if is_fraud and random.random() < 0.6:
            device_id = random.choice(self._fraud_pool.fraud_device_ids)
        else:
            device_id = hashlib.md5(str(uuid.uuid4()).encode()).hexdigest()[:16]

        device_type = random.choice(DEVICE_TYPES)
        if device_type == "ios":
            os_version = f"{random.randint(14, 17)}.{random.randint(0, 5)}"
        elif device_type == "android":
            os_version = f"{random.randint(10, 14)}.{random.randint(0, 5)}"
        else:
            os_version = "web"

        return DeviceFingerprint(
            device_id=device_id,
            device_type=device_type,
            os_version=os_version,
            app_version=f"{random.randint(5, 8)}.{random.randint(0, 9)}.{random.randint(0, 99)}",
            browser=random.choice(BROWSERS),
            screen_resolution=f"{random.choice([375, 390, 414, 1920])}x{random.choice([667, 844, 896, 1080])}"
        )

    def _generate_ip(self, is_fraud: bool = False) -> str:
        if is_fraud and random.random() < 0.5:
            return random.choice(self._fraud_pool.fraud_ips)
        return fake.ipv4()

    def _generate_product_name(self, category: str) -> str:
        adjectives = ["高端", "旗舰", "经典", "新款", "限量", "特惠", "豪华", "智能"]
        adj = random.choice(adjectives)
        return f"{adj}{category}商品"

    def _inject_fraud_pattern(self, order: Order, fraud_type: int) -> Order:
        if fraud_type == 1:
            same_ip = random.choice(self._fraud_pool.fraud_ips)
            order.ip = same_ip
            order.user_id = random.choice(self._fraud_pool.fraud_user_ids)
            order.pay_interval_ms = random.randint(100, 500)

        elif fraud_type == 2:
            same_device = random.choice(self._fraud_pool.fraud_device_ids)
            if order.device_fingerprint:
                order.device_fingerprint.device_id = same_device
            order.quantity = random.randint(10, 50)
            order.amount = round(order.price * order.quantity, 2)

        elif fraud_type == 3:
            order.price = round(order.price * 0.1, 2)
            order.amount = round(order.price * order.quantity, 2)
            order.user_level = random.randint(0, 1)
            order.register_days = random.randint(0, 1)
            order.history_order_count = random.randint(0, 1)

        elif fraud_type == 4:
            order.pay_interval_ms = random.randint(50, 200)
            order.history_order_count = random.randint(100, 500)
            order.register_days = random.randint(1, 7)

        return order

    def _inject_anomaly(self, order: Order) -> Order:
        anomaly_type = random.randint(1, 4)

        if anomaly_type == 1:
            order.amount = -1.0
            order.is_valid = False
        elif anomaly_type == 2:
            order.province = ""
            order.is_valid = False
        elif anomaly_type == 3:
            order.price = 0.0
            order.is_valid = False
        elif anomaly_type == 4:
            order.create_time = 0
            order.is_valid = False

        return order

    def generate_order(self) -> Order:
        self._order_counter += 1
        self._user_counter = random.randint(1, 200000)

        category = random.choice(CATEGORIES)
        price_range = CATEGORY_PRICE_RANGES[category]
        price = round(random.uniform(*price_range), 2)
        quantity = random.randint(1, 5)
        amount = round(price * quantity, 2)
        province = random.choice(PROVINCES)
        city = random.choice(CITY_MAP[province])

        create_time = int(time.time() * 1000)
        status = "paid" if random.random() > 0.15 else "created"
        pay_interval = random.randint(1000, 30000)
        pay_time = create_time + pay_interval if status == "paid" else 0
        pay_method = random.choice(PAY_METHODS) if status == "paid" else ""

        is_fraud = random.random() < self.fraud_rate

        order = Order(
            order_id=f"ORD{int(time.time())}{self._order_counter:08d}",
            user_id=self._user_counter,
            product_id=random.randint(1000, 99999),
            category=category,
            product_name=self._generate_product_name(category),
            price=price,
            quantity=quantity,
            amount=amount,
            province=province,
            city=city,
            status=status,
            pay_method=pay_method,
            create_time=create_time,
            pay_time=pay_time,
            is_valid=True,
            ip=self._generate_ip(is_fraud),
            device_fingerprint=self._generate_device_fingerprint(is_fraud),
            register_days=random.randint(1, 1000) if not is_fraud else random.randint(0, 7),
            history_order_count=random.randint(1, 200) if not is_fraud else random.randint(0, 5),
            pay_interval_ms=pay_interval if status == "paid" else 0,
            user_level=random.randint(1, 5) if not is_fraud else random.randint(0, 2)
        )

        if is_fraud:
            fraud_type = random.randint(1, 4)
            order = self._inject_fraud_pattern(order, fraud_type)

        if random.random() < self.anomaly_rate:
            order = self._inject_anomaly(order)

        return order

    def generate_batch(self, count: int) -> List[Dict]:
        return [self.generate_order().to_dict() for _ in range(count)]

    def to_json(self, order: Order) -> str:
        return json.dumps(order.to_dict(), ensure_ascii=False)
