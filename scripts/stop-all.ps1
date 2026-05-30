Write-Host "========================================" -ForegroundColor Red
Write-Host "  停止所有服务" -ForegroundColor Red
Write-Host "========================================" -ForegroundColor Red

Write-Host ""
Write-Host "停止 Docker 容器..." -ForegroundColor Yellow
docker-compose down

Write-Host ""
Write-Host "========================================" -ForegroundColor Green
Write-Host "  所有服务已停止!" -ForegroundColor Green
Write-Host "========================================" -ForegroundColor Green
