Write-Host "========================================" -ForegroundColor Cyan
Write-Host "  构建 Flink Job" -ForegroundColor Cyan
Write-Host "========================================" -ForegroundColor Cyan

Write-Host ""
Write-Host "[1/2] 编译打包 Flink Job..." -ForegroundColor Yellow
Set-Location flink-job
mvn clean package -DskipTests

Write-Host ""
Write-Host "[2/2] 复制 Jar 到 jobs 目录..." -ForegroundColor Yellow
Copy-Item target/ecommerce-realtime-job.jar jobs/ -Force

Write-Host ""
Write-Host "========================================" -ForegroundColor Green
Write-Host "  构建完成!" -ForegroundColor Green
Write-Host "========================================" -ForegroundColor Green
Write-Host ""
Write-Host "Jar 文件位置: flink-job/jobs/ecommerce-realtime-job.jar" -ForegroundColor Yellow
