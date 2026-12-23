#!/bin/bash
# 系统巡检脚本：服务状态 / 容器 / 端口 / 磁盘 / 内存
# 部署：/opt/prep-exam/monitor/health-check.sh，由 cron 每 5 分钟调用
LOG=/opt/prep-exam/logs/health.log
mkdir -p "$(dirname "$LOG")"

TS="$(date '+%Y-%m-%d %H:%M:%S')"
ALERTS=()

log() { printf '%s %s\n' "$TS" "$1" >> "$LOG"; }

# 1) systemd 服务（Nginx + 双实例后端）
for svc in nginx prep-exam-backend prep-exam-backend-2; do
  if [ "$(systemctl is-active "$svc" 2>/dev/null)" = "active" ]; then
    log "OK   service $svc active"
  else
    log "WARN service $svc NOT active"
    ALERTS+=("$svc")
  fi
done

# 2) Docker 容器（Oracle + Redis）
for c in oracle11g redis-stack; do
  st="$(sudo docker inspect -f '{{.State.Status}}' "$c" 2>/dev/null || echo missing)"
  if [ "$st" = "running" ]; then
    log "OK   container $c running"
  else
    log "WARN container $c $st"
    ALERTS+=("$c")
  fi
done

# 3) 本机监听端口
for port in 8088 8089 6379 1521; do
  if sudo ss -tln | grep -qE "(:${port}\b)"; then
    log "OK   port $port listening"
  else
    log "WARN port $port NOT listening"
    ALERTS+=("port:$port")
  fi
done

# 4) 磁盘使用率（阈值 85%）
DISK=$(df -P / | awk 'NR==2{gsub("%","",$5);print $5}')
if [ "$DISK" -ge 85 ]; then
  log "WARN disk usage ${DISK}% >= 85%"
  ALERTS+=("disk:${DISK}%")
else
  log "OK   disk usage ${DISK}%"
fi

# 5) 内存使用率（阈值 90%）
MEM=$(free | awk '/Mem:/{printf "%.0f", $3/$2*100}')
if [ "$MEM" -ge 90 ]; then
  log "WARN memory usage ${MEM}% >= 90%"
  ALERTS+=("mem:${MEM}%")
else
  log "OK   memory usage ${MEM}%"
fi

# 6) 汇总
if [ ${#ALERTS[@]} -gt 0 ]; then
  log "ALERT items: ${ALERTS[*]}"
else
  log "SUMMARY healthy"
fi
