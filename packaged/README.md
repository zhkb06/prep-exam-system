# 打包版（可直接部署）

本目录是 2026-12-21 完善版的**可部署产物**，无需 Maven / Node 构建，直接放到 Linux 服务器即可运行。

## 目录

```
packaged/
├── backend/
│   └── prep_exam_system_backend-1.0.0.jar   # Spring Boot 可执行 jar
├── frontend/
│   └── dist/                                # Vue 3 生产静态资源
├── db/
│   ├── 01-prep-exam-system-oracle-init.sql  # 全新库一键脚本（建用户 + 15 表 + 初始数据）
│   └── 02-prep-exam-system-oracle-upgrade.sql # 旧库升级脚本（公告表 + 审计表）
├── deploy/                                  # Docker / Nginx / systemd / 部署脚本
├── docs/                                    # 接口文档 + 最终部署流程
└── README-项目说明.md
```

## 三步部署

1. **数据库**
   - 全新库：用 `SYSTEM/SYS` 或 `prep_exam` 连接 Oracle，整文件执行 `db/01-prep-exam-system-oracle-init.sql`。
   - 旧库：整文件执行 `db/02-prep-exam-system-oracle-upgrade.sql`。
   - 脚本中业务用户为 `prep_exam`，密码 `123456`（仅用于本地/考核环境；真实生产请改密码并同步修改环境变量 `ORACLE_PASSWORD`）。
2. **后端**
   - 把 jar 放到 `/opt/prep-exam/app.jar`。
   - 设置 `/etc/prep-exam/backend.env`（`ORACLE_PASSWORD=123456` 等），用 systemd 或 `java -jar` 启动。
3. **前端**
   - 把 `frontend/dist` 放到 `/var/www/prep-exam`。
   - Nginx 配置用 `deploy/nginx/prep-exam.baremetal.conf`，`/api` 反代到 `127.0.0.1:8088`。

完整步骤见 `docs/最终部署流程.md`。

## 验收

```bash
curl -s http://127.0.0.1:8088/api/meta/subjects | head -c 200
curl -I http://127.0.0.1/
```

浏览器访问 `http://服务器IP`，用 `admin/123456`、`teacher/123456`、`student/123456` 分别验证三端。
