Write-Host "========================================" -ForegroundColor Cyan
Write-Host "  提交 Flink Job" -ForegroundColor Cyan
Write-Host "========================================" -ForegroundColor Cyan

$JAR_FILE = "flink-job/jobs/ecommerce-realtime-job.jar"

if (-not (Test-Path $JAR_FILE)) {
    Write-Host ""
    Write-Host "错误: Jar 文件不存在, 请先构建!" -ForegroundColor Red
    Write-Host "请运行: scripts/build-flink-job.ps1" -ForegroundColor Yellow
    exit 1
}

Write-Host ""
Write-Host "提交 Job 到 Flink 集群..." -ForegroundColor Yellow
docker exec o28-jobmanager-1 flink run -d /opt/flink/usrlib/ecommerce-realtime-job.jar

Write-Host ""
Write-Host "========================================" -ForegroundColor Green
Write-Host "  Job 提交成功!" -ForegroundColor Green
Write-Host "========================================" -ForegroundColor Green
Write-Host ""
Write-Host "查看 Job: http://localhost:8081" -ForegroundColor Yellow
