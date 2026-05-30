Write-Host "========================================" -ForegroundColor Cyan
Write-Host "  启动前端监控大屏" -ForegroundColor Cyan
Write-Host "========================================" -ForegroundColor Cyan

Write-Host ""
Write-Host "[1/2] 安装 npm 依赖..." -ForegroundColor Yellow
Set-Location dashboard
npm install

Write-Host ""
Write-Host "[2/2] 启动开发服务器..." -ForegroundColor Yellow
npm run dev
