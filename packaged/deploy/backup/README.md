# Oracle 备份与恢复（4.5）

## 文件
- `oracle-backup.sh`：expdp 逻辑备份脚本，schemas=PREP_EXAM，保留 7 天
- `backup.env.example`：密码文件模板，放到 `/etc/prep-exam/backup.env`（600 权限）

## 首次准备
1. 把 `backup.env.example` 复制为 `/etc/prep-exam/backup.env`，填入 system 密码，`chmod 600`。
2. 建目录（脚本会自动 mkdir）：`sudo mkdir -p /opt/prep-exam/backup/dumps /opt/prep-exam/backup/logs`。
3. 手动跑一次：`sudo /opt/prep-exam/backup/oracle-backup.sh`，确认 `logs/backup-history.log` 有 done 记录。
4. 配 cron 每日 02:00：`sudo crontab -e` 加一行：
   `0 2 * * * /opt/prep-exam/backup/oracle-backup.sh >> /opt/prep-exam/backup/logs/cron.log 2>&1`

## 恢复演练（impdp 到临时用户，不动生产）
见 `docs/02-部署与运维/阶段四-双实例负载均衡部署.md` 的 4.5 章节。详细步骤与校验 SQL 在该文档。
