#!/usr/bin/env bash
# ============================================================
# 专升本智能备考系统 · 一键部署 / 更新脚本（裸机 Nginx + systemd 双实例，需 root）
# 用法：
#   sudo ./deploy/deploy-baremetal.sh               # 自动：有源码则构建，否则用发布包现成 jar + dist
#   sudo ./deploy/deploy-baremetal.sh --skip-build  # 跳过构建，直接用现成 jar + dist（推荐在 VM 发布包目录使用）
# 兼容两种目录：
#   1) 发布包目录 packaged/：backend/prep_exam_system_backend-1.0.0.jar + frontend/dist
#   2) 源码工程根目录：backend/prep_exam_system_backend/target/*.jar + frontend/dist
# 幂等安全：
#   - 已存在的 /etc/prep-exam/*.env 不会被覆盖；backend-2.env 缺失时自动由 backend.env 派生（仅改端口）
#   - 自动识别双实例：存在 prep-exam-backend-2.service 时按集群模式安装双实例 + cluster Nginx 配置
#   - 前端用 rsync --delete 同步（清理旧 hash 资源，保留 materials/）
#   - 部署完成后自动做健康检查与关键接口验证
# ============================================================
set -euo pipefail

if [ "$(id -u)" -ne 0 ]; then
  echo "[错误] 请使用 root 或 sudo 执行本脚本"
  exit 1
fi

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
APP_DIR="/opt/prep-exam"
WEB_DIR="/var/www/prep-exam"
ENV_DIR="/etc/prep-exam"
ENV_FILE="$ENV_DIR/backend.env"
ENV2_FILE="$ENV_DIR/backend-2.env"
SERVICE1="prep-exam-backend"
SERVICE2="prep-exam-backend-2"
NGINX_CONF="/etc/nginx/conf.d/prep-exam.conf"
JAR_NAME="prep_exam_system_backend-1.0.0.jar"
PORT1=8088
PORT2=8089

SKIP_BUILD=0
for arg in "$@"; do
  case "$arg" in
    --skip-build) SKIP_BUILD=1 ;;
    -h|--help)
      echo "用法：sudo $0 [--skip-build]"
      echo "  --skip-build  跳过构建，直接复用现成 jar 与 frontend/dist"
      exit 0
      ;;
    *) echo "[错误] 未知参数：$arg"; exit 1 ;;
  esac
done

# ---------- 0. 识别 artifacts 来源与集群模式 ----------
SRC_JAR=""
SRC_DIST=""
SRC_PROJECT=""
if [ -f "$ROOT/backend/prep_exam_system_backend/pom.xml" ] && [ -f "$ROOT/frontend/package.json" ]; then
  SRC_PROJECT="$ROOT"
  SRC_JAR="$ROOT/backend/prep_exam_system_backend/target/$JAR_NAME"
  SRC_DIST="$ROOT/frontend/dist"
elif [ -f "$ROOT/backend/$JAR_NAME" ]; then
  SRC_PROJECT=""
  SRC_JAR="$ROOT/backend/$JAR_NAME"
  SRC_DIST="$ROOT/frontend/dist"
else
  echo "[错误] 未找到后端 jar：$ROOT/backend/$JAR_NAME（发布包目录）或 $ROOT/backend/prep_exam_system_backend/target/$JAR_NAME（源码目录）"
  exit 1
fi

CLUSTER=0
if [ -f "$ROOT/deploy/systemd/${SERVICE2}.service" ] && [ -f "$ROOT/deploy/nginx/prep-exam.cluster.conf" ]; then
  CLUSTER=1
fi

echo "==> 部署目录：$ROOT"
echo "==> 产物来源：$SRC_JAR"
echo "==> 部署模式：$([ "$CLUSTER" -eq 1 ] && echo "双实例（${PORT1} + ${PORT2}）+ Nginx 集群配置" || echo "单实例（${PORT1}）")"

# ---------- 1. 环境检查 ----------
check_java() {
  local java_bin="${JAVA_HOME:+$JAVA_HOME/bin/}java"
  command -v "$java_bin" >/dev/null 2>&1 || java_bin="$(command -v java || true)"
  [ -n "$java_bin" ] || { echo "[错误] 未找到 Java，请安装 JDK 21 并配置 JAVA_HOME"; exit 1; }
  local ver major
  ver="$("$java_bin" -version 2>&1 | awk -F'"' '/version/ {print $2; exit}')"
  major="${ver%%.*}"
  if [ "$major" = "1" ]; then major="$(echo "$ver" | cut -d. -f2)"; fi
  if [ "${major:-0}" -lt 21 ]; then
    echo "[错误] 当前 Java 版本为 $ver，需要 JDK 21。请安装后执行 export JAVA_HOME=/path/to/jdk-21"
    exit 1
  fi
  echo "[OK] Java $ver"
}

check_node() {
  command -v node >/dev/null 2>&1 || { echo "[错误] 未找到 Node.js，请安装 Node.js 22.18+"; exit 1; }
  command -v npm >/dev/null 2>&1 || { echo "[错误] 未找到 npm"; exit 1; }
  local v major minor
  v="$(node -v | sed 's/^v//')"
  major="${v%%.*}"
  minor="$(echo "$v" | cut -d. -f2)"
  if [ "$major" -lt 22 ] || [ "$major" -eq 23 ] \
     || { [ "$major" -eq 22 ] && [ "${minor:-0}" -lt 18 ]; } \
     || { [ "$major" -eq 24 ] && [ "${minor:-0}" -lt 12 ]; }; then
    echo "[错误] 当前 Node.js 为 v$v，前端要求 Node ^22.18.0 或 >=24.12.0"
    exit 1
  fi
  echo "[OK] Node.js v$v"
}

command -v systemctl >/dev/null 2>&1 || { echo "[错误] 当前系统未使用 systemd，无法安装服务，请改用 Docker 方案"; exit 1; }
check_java

if [ "$SKIP_BUILD" -eq 0 ] && [ -n "$SRC_PROJECT" ]; then
  check_node
  echo "==> 构建后端可执行 jar（跳过测试）..."
  (cd "$SRC_PROJECT/backend/prep_exam_system_backend" && bash ./mvnw -B -DskipTests package)
  echo "==> 构建前端静态资源..."
  (cd "$SRC_PROJECT/frontend" && npm ci --no-audit --no-fund && npm run build)
else
  if [ "$SKIP_BUILD" -eq 0 ] && [ -z "$SRC_PROJECT" ]; then
    echo "==> 发布包目录无源码，自动使用现成 jar 与 dist（等同 --skip-build）"
  else
    echo "==> 跳过构建，复用现成 jar 与 dist"
  fi
fi
[ -f "$SRC_JAR" ] || { echo "[错误] 未找到后端 jar：$SRC_JAR"; exit 1; }
[ -f "$SRC_DIST/index.html" ] || { echo "[错误] 未找到前端构建产物：$SRC_DIST/index.html"; exit 1; }

# ---------- 2. 运行账号与目录 ----------
if ! getent group prepexam >/dev/null 2>&1; then
  groupadd --system prepexam
fi
if ! id -u prepexam >/dev/null 2>&1; then
  useradd --system --gid prepexam --no-create-home --shell /usr/sbin/nologin prepexam
  echo "已创建系统用户 prepexam"
fi
install -d -m 0750 -o prepexam -g prepexam "$APP_DIR" "$APP_DIR/logs" "$APP_DIR/backup" "$APP_DIR/backup/dumps" "$APP_DIR/backup/logs" "$APP_DIR/monitor"
install -d -m 0755 -o www-data -g www-data "$WEB_DIR"
install -d -m 0750 -o root -g root "$ENV_DIR"

# ---------- 3. 安装后端 jar 与前端静态资源 ----------
echo "==> 部署后端 jar 到 $APP_DIR ..."
install -m 0644 -o prepexam -g prepexam "$SRC_JAR" "$APP_DIR/$JAR_NAME"

echo "==> 部署前端静态资源到 $WEB_DIR ..."
if command -v rsync >/dev/null 2>&1; then
  rsync -a --delete "$SRC_DIST/" "$WEB_DIR/"
else
  find "$WEB_DIR" -mindepth 1 -maxdepth 1 -exec rm -rf {} +
  cp -a "$SRC_DIST/." "$WEB_DIR/"
fi
chown -R www-data:www-data "$WEB_DIR"

# ---------- 4. 环境变量文件（已存在不覆盖） ----------
ENV_CREATED=0
if [ ! -f "$ENV_FILE" ]; then
  install -m 0600 -o root -g root "$ROOT/deploy/backend.env.example" "$ENV_FILE"
  ENV_CREATED=1
  echo "已生成后端环境变量模板：$ENV_FILE（需填写 Oracle / Redis 凭据）"
fi
if [ "$CLUSTER" -eq 1 ]; then
  if [ ! -f "$ENV2_FILE" ]; then
    if [ "$ENV_CREATED" -eq 0 ]; then
      # 由实例 1 的配置派生实例 2，只改端口
      sed "s/^SERVER_PORT=.*/SERVER_PORT=${PORT2}/" "$ENV_FILE" > "$ENV2_FILE"
      chown root:root "$ENV2_FILE"; chmod 0600 "$ENV2_FILE"
      echo "已由 backend.env 派生生成实例 2 配置：$ENV2_FILE（只改了 SERVER_PORT=${PORT2}）"
    else
      install -m 0600 -o root -g root "$ROOT/deploy/backend-2.env.example" "$ENV2_FILE"
      echo "已生成实例 2 环境变量模板：$ENV2_FILE（需填写 Oracle / Redis 凭据）"
    fi
  fi
fi

# ---------- 5. systemd 服务 ----------
echo "==> 安装 systemd 服务 ..."
install -m 0644 "$ROOT/deploy/systemd/${SERVICE1}.service" "/etc/systemd/system/${SERVICE1}.service"
systemctl enable "$SERVICE1" >/dev/null 2>&1 || true
if [ "$CLUSTER" -eq 1 ]; then
  install -m 0644 "$ROOT/deploy/systemd/${SERVICE2}.service" "/etc/systemd/system/${SERVICE2}.service"
  systemctl enable "$SERVICE2" >/dev/null 2>&1 || true
fi
systemctl daemon-reload

# ---------- 6. Nginx ----------
if command -v nginx >/dev/null 2>&1; then
  echo "==> 配置 Nginx ..."
  if [ "$CLUSTER" -eq 1 ]; then
    install -m 0644 "$ROOT/deploy/nginx/prep-exam.cluster.conf" "$NGINX_CONF"
  else
    install -m 0644 "$ROOT/deploy/nginx/prep-exam.baremetal.conf" "$NGINX_CONF"
  fi
  for f in /etc/nginx/sites-enabled/default /etc/nginx/conf.d/default.conf; do
    if [ -e "$f" ]; then
      mv "$f" "${f}.disabled-by-prep-exam"
      echo "已停用默认站点：$f"
    fi
  done
  nginx -t
else
  echo "[警告] 未找到 nginx，跳过 Nginx 配置"
fi

# ---------- 7. 首次部署未填 env 时停止并打印指引 ----------
if [ "$ENV_CREATED" -eq 1 ]; then
  echo
  echo "============================================================"
  echo "首次部署：环境变量文件尚未填写，暂未启动后端服务。"
  echo "请先完成："
  echo "  1) 在 Oracle 11g 中执行 db/01-prep-exam-system-oracle-init.sql 建表"
  echo "  2) 编辑 $ENV_FILE 填写 ORACLE_URL / ORACLE_USER / ORACLE_PASSWORD / REDIS_*"
  echo "     （双实例：$ENV2_FILE 也需填写，或从 backend.env 复制后只改端口）"
  echo "  3) 重新执行本脚本：sudo $0 --skip-build"
  echo "============================================================"
  exit 0
fi

# ---------- 8. 启动 / 重启并验收 ----------
echo "==> 重启后端服务 ..."
systemctl restart "$SERVICE1"
if [ "$CLUSTER" -eq 1 ]; then
  systemctl restart "$SERVICE2"
fi
if command -v nginx >/dev/null 2>&1; then
  systemctl enable --now nginx >/dev/null 2>&1 || true
  if nginx -t >/dev/null 2>&1; then
    systemctl reload nginx || systemctl restart nginx
  fi
fi

echo "==> 等待服务启动（12 秒）..."
sleep 12

FAILED=0
check_health() {
  local name="$1" url="$2"
  local body
  if body="$(curl -fsS --max-time 5 "$url" 2>/dev/null)" && echo "$body" | grep -q '"status":"UP"'; then
    echo "[OK]   $name：UP"
  else
    echo "[FAIL] $name：$url 未返回 UP"
    FAILED=$((FAILED + 1))
  fi
}
check_http() {
  local name="$1" url="$2" code
  code="$(curl -s -o /dev/null -w '%{http_code}' --max-time 5 "$url" 2>/dev/null || echo 000)"
  if [ "$code" = "200" ]; then
    echo "[OK]   $name：HTTP 200"
  else
    echo "[FAIL] $name：HTTP $code"
    FAILED=$((FAILED + 1))
  fi
}

echo "==> 部署验收："
systemctl is-active --quiet "$SERVICE1" && echo "[OK]   服务 $SERVICE1 active" || { echo "[FAIL] 服务 $SERVICE1 未运行"; FAILED=$((FAILED + 1)); }
if [ "$CLUSTER" -eq 1 ]; then
  systemctl is-active --quiet "$SERVICE2" && echo "[OK]   服务 $SERVICE2 active" || { echo "[FAIL] 服务 $SERVICE2 未运行"; FAILED=$((FAILED + 1)); }
fi
check_health "实例 1（${PORT1}）健康检查" "http://127.0.0.1:${PORT1}/actuator/health"
if [ "$CLUSTER" -eq 1 ]; then
  check_health "实例 2（${PORT2}）健康检查" "http://127.0.0.1:${PORT2}/actuator/health"
fi
check_http "首页" "http://127.0.0.1/"
check_http "备考资料索引" "http://127.0.0.1/materials/index.json"
check_http "报考大类接口" "http://127.0.0.1/api/meta/categories"

echo
if [ "$FAILED" -gt 0 ]; then
  echo "[错误] 部署验收有 ${FAILED} 项未通过，请查看日志："
  echo "  journalctl -u $SERVICE1 -n 60 --no-pager"
  [ "$CLUSTER" -eq 1 ] && echo "  journalctl -u $SERVICE2 -n 60 --no-pager"
  exit 1
fi
echo "🎉 一键部署完成并验收通过：jar=$JAR_NAME，模式=$([ "$CLUSTER" -eq 1 ] && echo 双实例 || echo 单实例)"
echo "验证命令："
echo "  curl -s http://127.0.0.1:${PORT1}/actuator/health; echo"
[ "$CLUSTER" -eq 1 ] && echo "  curl -s http://127.0.0.1:${PORT2}/actuator/health; echo"
echo "  curl -s http://127.0.0.1/api/meta/categories | head -c 120; echo"
echo "  sha256sum $APP_DIR/$JAR_NAME"
