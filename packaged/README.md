# 打包版（可直接部署）

本目录是 **2026-12-23 定稿版**的**可部署产物**，无需 Maven / Node 构建，直接放到 Linux 服务器即可运行。

> 演示与部署口令统一为 `123456`（仅限教学/演示环境，正式对外前请改为强密码）。
> 后端 jar SHA256：`477991f0c4bf1000d417d26509c9df725b2ed24256722624c13e80074308ca03`（见 `SHA256SUMS.txt`）。

## 目录

```
packaged/
├── backend/
│   └── prep_exam_system_backend-1.0.0.jar   # Spring Boot 可执行 jar
├── frontend/
│   └── dist/                                # Vue 3 生产静态资源（含 materials 备考资料）
├── db/
│   ├── 01-prep-exam-system-oracle-init.sql  # 全新库一键脚本（建用户 + 21 张表 + 初始数据）
│   └── 02-prep-exam-system-oracle-upgrade.sql # 旧库升级脚本
├── deploy/                                  # 一键脚本 / Docker / Nginx / systemd / 备份 / 监控
├── ansible/                                 # 幂等部署 playbook（site.yml）
├── docs/                                    # 全部文档与阶段五提交物
├── 阶段五提交物_2026-12-23.zip              # 阶段五提交压缩包（文档 + 截图 + 附件）
├── README-项目说明.md
└── SHA256SUMS.txt
```

## 部署方式（任选其一）

| 方式 | 命令 / 入口 | 说明 |
| --- | --- | --- |
| 一键裸机部署 | `sudo bash deploy/deploy-baremetal.sh` | 自动识别双实例与集群 Nginx，90 秒健康验收 |
| Ansible 幂等部署 | `cd ansible && ansible-playbook -i inventory.ini site.yml` | 见 `ansible/README.md` |
| Docker 课程版 | `sudo bash deploy/deploy-docker.sh` | Oracle + Redis + 后端 + 前端 四容器，见 `deploy/course/README.md` |
| 手动三步 | 见下 | 适合首次理解部署结构 |

### 手动三步

1. **数据库**
   - 全新库：用 `SYSTEM/SYS` 或 `prep_exam` 连接 Oracle，整文件执行 `db/01-prep-exam-system-oracle-init.sql`。
   - 旧库：整文件执行 `db/02-prep-exam-system-oracle-upgrade.sql`。
   - 脚本中业务用户为 `prep_exam`，密码 `"123456"`（数字开头需双引号；仅用于本地/考核环境，正式生产请改密码并同步修改环境变量 `ORACLE_PASSWORD`）。
2. **后端**
   - 把 jar 放到 `/opt/prep-exam/prep_exam_system_backend-1.0.0.jar`（属主 `prepexam:prepexam`）。
   - 设置 `/etc/prep-exam/backend.env`（`ORACLE_PASSWORD=123456`、`APP_SESSION_STORE=redis` 等，权限 600），用 systemd（`prep-exam-backend` / `prep-exam-backend-2`）或 `java -jar` 启动。
3. **前端**
   - 把 `frontend/dist` 同步到 `/var/www/prep-exam`（属主 `www-data`）。
   - Nginx 配置用 `deploy/nginx/prep-exam.baremetal.conf`（单实例）或 `prep-exam.cluster.conf`（双实例负载均衡），`/api` 反代到后端。

完整步骤见 `docs/02-部署与运维/最终部署流程.md` 与 `docs/02-部署与运维/阶段三-应用部署.md`。

## 验收

```bash
curl -s http://127.0.0.1:8088/actuator/health
curl -s http://127.0.0.1:8089/actuator/health
curl -I http://127.0.0.1/
curl -s http://127.0.0.1/api/meta/categories | head -c 200
```

浏览器访问 `http://服务器IP`，用 `admin/123456`、`teacher/123456`、`student/123456` 分别验证三端。
