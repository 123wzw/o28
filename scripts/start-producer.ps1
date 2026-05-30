Write-Host "========================================" -ForegroundColor Cyan
Write-Host "  启动 Kafka 订单模拟器" -ForegroundColor Cyan
Write-Host "========================================" -ForegroundColor Cyan

Write-Host ""
Write-Host "[1/2] 安装 Python 依赖..." -ForegroundColor Yellow
Set-Location kafka-producer
pip install -r requirements.txt

Write-Host ""
Write-Host "[2/2] 启动模拟器..." -ForegroundColor Yellow
python main.py
