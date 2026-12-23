#!/bin/bash
# Oracle 11g XE 逻辑备份（expdp）+ 7 天轮转
# 部署：/opt/prep-exam/backup/oracle-backup.sh，由 cron 每日调用
# 前提：数据库已创建 DIRECTORY 对象 PUMP_DIR -> /opt/prep-exam/backup/dumps
set -e

BACKUP_DIR=/opt/prep-exam/backup/dumps
LOG_DIR=/opt/prep-exam/backup/logs
KEEP_DAYS=7
DATE_TAG=$(date +%Y%m%d_%H%M%S)
DUMP_FILE="prepexam_${DATE_TAG}.dmp"
LOG_FILE="expdp_${DATE_TAG}.log"

mkdir -p "$BACKUP_DIR" "$LOG_DIR"

# 从 env 读取 system 密码（system 用户有 expdp 权限）
ENV_FILE=/etc/prep-exam/backup.env
if [ -f "$ENV_FILE" ]; then
  set -a; . "$ENV_FILE"; set +a
fi
SYS_PWD="${ORACLE_SYSTEM_PASSWORD:-}"

if [ -z "$SYS_PWD" ]; then
  echo "[$(date)] ERROR: ORACLE_SYSTEM_PASSWORD 未设置" >&2
  exit 1
fi

# 容器内 /u01/... 对应宿主机 $BACKUP_DIR（directory 对象指向容器内路径）
# gvenzl 镜像默认 ORACLE_BASE 数据卷；DIRECTORY 建在 /opt/prep-exam/backup/dumps 挂进容器更稳妥，
# 这里采用 data pump 默认目录 DATA_PUMP_DIR（gvenzl 已授权），dump 落在容器 /u01/app/oracle/admin/XE/dpdump/，
# 再通过 docker cp 拷到宿主机归档目录。
# 注意：Oracle 11g XE 不支持 COMPRESSION 选项（ORA-00439 企业版特性），故不加 compression
sudo docker exec oracle11g sh -c "expdp system/${SYS_PWD} directory=DATA_PUMP_DIR dumpfile=${DUMP_FILE} logfile=${LOG_FILE} schemas=PREP_EXAM" \
  >> "$LOG_DIR/expdp-console.log" 2>&1

# 找到容器内 dump 实际路径并拷出
CONTAINER_DUMP=$(sudo docker exec oracle11g sh -c "ls -1t /u01/app/oracle/admin/XE/dpdump/${DUMP_FILE} 2>/dev/null | head -1" || true)
if [ -z "$CONTAINER_DUMP" ]; then
  CONTAINER_DUMP=$(sudo docker exec oracle11g sh -c "find /u01 -name '${DUMP_FILE}' 2>/dev/null | head -1" || true)
fi
if [ -n "$CONTAINER_DUMP" ]; then
  sudo docker cp "oracle11g:${CONTAINER_DUMP}" "$BACKUP_DIR/${DUMP_FILE}"
  sudo docker exec oracle11g rm -f "$CONTAINER_DUMP"
fi

# 清理容器内日志、宿主机 7 天前的备份
sudo docker exec oracle11g sh -c "find /u01 -name 'expdp_*.log' -mtime +7 -delete" 2>/dev/null || true
find "$BACKUP_DIR" -name 'prepexam_*.dmp' -mtime +"$KEEP_DAYS" -delete

echo "[$(date)] backup done: ${DUMP_FILE} size=$(du -h "$BACKUP_DIR/${DUMP_FILE}" 2>/dev/null | cut -f1)" >> "$LOG_DIR/backup-history.log"
