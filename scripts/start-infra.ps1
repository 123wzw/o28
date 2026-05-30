Write-Host "========================================" -ForegroundColor Cyan
Write-Host "  启动基础设施 (Kafka, Redis, Flink)" -ForegroundColor Cyan
Write-Host "========================================" -ForegroundColor Cyan

Write-Host ""
Write-Host "[1/3] 启动 Docker 容器..." -ForegroundColor Yellow
docker-compose up -d

Write-Host ""
Write-Host "[2/3] 等待服务启动..." -ForegroundColor Yellow
$count = 0
while ($count -lt 30) {
    $kafkaStatus = docker inspect -f '{{.State.Health.Status}}' o28-kafka-1 2>$null
    $redisStatus = docker inspect -f '{{.State.Status}}' o28-redis-1 2>$null
    $flinkStatus = docker inspect -f '{{.State.Status}}' o28-jobmanager-1 2>$null

    if ($kafkaStatus -eq "healthy" -and $redisStatus -eq "running" -and $flinkStatus -eq "running") {
        Write-Host "所有服务已启动!" -ForegroundColor Green
        break
    }
    Start-Sleep -Seconds 3
    $count++
    Write-Host "等待中... ${count}/30" -ForegroundColor Gray
}

Write-Host ""
Write-Host "[3/3] 创建 Kafka Topic..." -ForegroundColor Yellow
docker exec o28-kafka-1 kafka-topics.sh --create --topic ecommerce_orders --bootstrap-server localhost:9092 --partitions 6 --replication-factor 1 2>$null

Write-Host ""
Write-Host "========================================" -ForegroundColor Green
Write-Host "  基础设施启动完成!" -ForegroundColor Green
Write-Host "========================================" -ForegroundColor Green
Write-Host ""
Write-Host "访问地址:" -ForegroundColor Yellow
Write-Host "  Flink UI:      http://localhost:8081" -ForegroundColor White
Write-Host "  Kafka UI:      http://localhost:8080" -ForegroundColor White
Write-Host "  Redis Insight: http://localhost:5540" -ForegroundColor White
Write-Host ""
