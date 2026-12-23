#!/usr/bin/env bash
# ============================================================
# 专升本智能备考系统 · Docker Compose 一键部署 / 更新脚本
# 用法：./deploy/deploy-docker.sh
# 适用：一台干净的 Docker 宿主机（Oracle 11g XE + Redis Stack + 后端 + 前端全容器化）
# 前置：已安装 Docker 与 Compose v2 插件
# 说明：使用 deploy/course/docker-compose.course.yml；首次会生成 deploy/course/.env（权限 600）
#       注意：该编排使用独立数据卷（prep-oracle-data / prep-redis-data）并占用 80/1521/6379，
#             不要与线上 systemd（nginx + prep-exam-backend）+ oracle11g/redis-stack 容器在同一台机器上同时启动。
# ============================================================
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

COMPOSE_FILE="$ROOT/deploy/course/docker-compose.course.yml"
ENV_FILE="$ROOT/deploy/course/.env"
ENV_EXAMPLE="$ROOT/deploy/course/.env.example"

if ! command -v docker >/dev/null 2>&1; then
  echo "[错误] 未找到 docker，请先安装 Docker Engine：https://docs.docker.com/engine/install/"
  exit 1
fi

if docker compose version >/dev/null 2>&1; then
  COMPOSE=(docker compose)
elif command -v docker-compose >/dev/null 2>&1; then
  COMPOSE=(docker-compose)
else
  echo "[错误] 未找到 docker compose 插件或 docker-compose，请安装 docker-compose-v2 / docker-compose-plugin"
  exit 1
fi

if [ ! -f "$COMPOSE_FILE" ]; then
  echo "[错误] 未找到编排文件：$COMPOSE_FILE"
  exit 1
fi

if [ ! -f "$ENV_FILE" ]; then
  cp "$ENV_EXAMPLE" "$ENV_FILE"
  chmod 600 "$ENV_FILE"
  echo "[首次部署] 已生成环境变量文件：$ENV_FILE（权限 600）"
  echo "请按文件内注释确认 ORACLE_PASSWORD / REDIS_PASSWORD 等密码（各服务会共用同一份 .env）。"
  echo
  echo "首次启动建议分两步（先起数据库与缓存、在 DataGrip 建表后再起应用）："
  echo "  1) ${COMPOSE[*]} -f $COMPOSE_FILE --env-file $ENV_FILE up -d oracle11g redis-stack"
  echo "  2) 在 DataGrip 用 system 连接执行 db/01-prep-exam-system-oracle-init.sql 建表"
  echo "  3) 重新执行本脚本：$0"
  exit 0
fi

# 同机若已有 systemd 版本在运行，明确警告并阻止误操作（避免端口/容器名冲突）
if command -v systemctl >/dev/null 2>&1; then
  if systemctl is-active --quiet prep-exam-backend 2>/dev/null || systemctl is-active --quiet nginx 2>/dev/null; then
    echo "[警告] 检测到本机正在运行 systemd 版本（nginx / prep-exam-backend）。"
    echo "       Compose 方案会占用 80/1521/6379 端口，并与现有 oracle11g / redis-stack 容器重名冲突。"
    echo "       请只保留一种部署方式：先停用 systemd 服务与旧容器，或改用 deploy-baremetal.sh。"
    echo "       确认要继续（例如在测试环境）请设置 FORCE_DOCKER_DEPLOY=1 后重试。"
    if [ "${FORCE_DOCKER_DEPLOY:-0}" != "1" ]; then
      exit 1
    fi
  fi
fi

echo "==> 开始构建并启动容器（Compose 文件：$COMPOSE_FILE）..."
"${COMPOSE[@]}" -f "$COMPOSE_FILE" --env-file "$ENV_FILE" up -d --build

echo
echo "==> 容器状态："
"${COMPOSE[@]}" -f "$COMPOSE_FILE" --env-file "$ENV_FILE" ps

PORT="$(grep -E '^WEB_PORT=' "$ENV_FILE" | tail -1 | cut -d= -f2- || true)"
PORT="${PORT:-80}"
HOST_IP="$(hostname -I 2>/dev/null | awk '{print $1}')"
if [ "$PORT" = "80" ]; then
  URL="http://${HOST_IP:-127.0.0.1}"
else
  URL="http://${HOST_IP:-127.0.0.1}:$PORT"
fi

echo
echo "==> 等待后端就绪（最多约 3 分钟；Oracle 首次启动较慢）..."
for i in $(seq 1 36); do
  code="$(curl -s -o /dev/null -w '%{http_code}' --max-time 3 "http://127.0.0.1:${PORT}/api/meta/categories" 2>/dev/null || true)"
  if [ "$code" = "200" ]; then
    echo "[OK] 接口 /api/meta/categories 已返回 200"
    break
  fi
  echo "  waiting... ($i/36)"
  sleep 5
done

echo
echo "部署完成，访问地址：${URL}"
echo "查看后端日志：${COMPOSE[*]} -f $COMPOSE_FILE logs -f backend"
echo "若页面可打开但接口异常（502/500），请检查 ${COMPOSE[*]} -f $COMPOSE_FILE logs backend 中的 Oracle 连接与建表情况。"
