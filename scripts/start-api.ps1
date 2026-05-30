Write-Host "========================================" -ForegroundColor Cyan
Write-Host "  启动 API 网关" -ForegroundColor Cyan
Write-Host "========================================" -ForegroundColor Cyan

Write-Host ""
Write-Host "[1/2] 安装 Python 依赖..." -ForegroundColor Yellow
Set-Location redis
pip install -r requirements.txt

Write-Host ""
Write-Host "[2/2] 启动 API 服务..." -ForegroundColor Yellow
python api_gateway.py
