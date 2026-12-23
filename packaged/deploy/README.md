# Linux 部署指南（Docker Compose / Nginx + systemd）

本文档说明如何把「专升本智能备考系统」部署到一台 Linux 服务器。系统由 **Vue 3 前端（Nginx 托管）+ Spring Boot 后端 + Oracle 11g 数据库 + Redis 缓存** 组成。

```
                ┌──────────────────────── Linux 服务器 ────────────────────────┐
 浏览器 ──:80/443─► Nginx ── 静态文件（Vue dist）                               │
                   │   └── /api/** 反向代理 ──► Spring Boot :8088 ──► Oracle 11g │
                   │                                  │        （外部已有实例）  │
                   │                                  └──► Redis :6379（缓存/榜单）│
                   └──────────────────────────────────────────────────────────────┘
```

> **Oracle 11g 说明**：Oracle 11g 为商业授权数据库，没有合适的官方容器镜像，本方案**不将 Oracle 放入 Docker**，而是让后端连接你已有的 Oracle 11g（同机或内网其他服务器均可）。Redis 在 Docker 方案中由 Compose 启动，在裸机方案中由系统 Redis 提供。

部署提供两种方式，任选其一：

| 方案 | 适用场景 | 需要安装 | 入口脚本 |
| --- | --- | --- | --- |
| **方案一：Docker Compose**（推荐） | 服务器可装 Docker，希望环境统一、升级简单、无需配置 JDK/Node | Docker + Compose 插件 | `deploy/deploy-docker.sh` |
| **方案二：Nginx + systemd（裸机）** | 不想用 Docker，或 Oracle 与本系统同机 | JDK 21、Node.js ≥22.18（仅构建时）、Nginx、Redis | `deploy/deploy-baremetal.sh` |

> 如果你的环境与课程复习资料一致（`wnameless/oracle-xe-11g-r2` Oracle 11g XE + `redis/redis-stack` + 宿主机 systemd jar + Nginx `sites-available` 前后端分离），可直接看更贴合的 **[`course/README.md`](course/README.md)**（一键全栈：`docker-compose.course.yml`）。

---

## 0. 部署前准备（两种方案通用）

### 0.1 服务器要求

- Linux x86_64（Ubuntu 22.04/24.04、Debian 12、Rocky/AlmaLinux 9 等）
- 建议 2 核 4G 及以上（Docker 镜像构建阶段需要约 2G 内存；若内存紧张可在本地构建好产物后使用 `--skip-build` 或提前 `docker compose build` 后复用镜像缓存）
- 磁盘：镜像 + 日志 + Redis 持久化约 2GB 起
- 网络：对外开放 80（或自定义 `WEB_PORT`）；**不要**对外开放 8088、6379、1521，仅本机/内网互通
- 时区：容器与 JVM 已统一设置为 `Asia/Shanghai`

### 0.2 Oracle 11g 初始化（必须）

1. 确认 Oracle 11g 实例已启动、监听正常，业务用户可登录：

```bash
lsnrctl status          # 查看监听与 Service/SID（常见服务名 orcl；XE 版为 XE）
tnsping orcl            # 测试连通性（可选）
```

2. 若尚未创建业务用户，用 `sysdba` 登录创建并授权（表空间按实际调整）：

```sql
CREATE USER prep_exam IDENTIFIED BY "YourStrongPass#2026"
  DEFAULT TABLESPACE USERS QUOTA UNLIMITED ON USERS
  TEMPORARY TABLESPACE TEMP;
GRANT CONNECT, RESOURCE TO prep_exam;   -- RESOURCE 已含建表/序列/触发器权限
```

3. 在 **DataGrip**（连接业务用户 `prep_exam`）或 `sqlplus` 中**按顺序**执行建表与初始数据脚本：

```bash
sqlplus prep_exam/你的密码@//127.0.0.1:1521/orcl @db/01-prep-exam-system-oracle-init.sql
sqlplus prep_exam/你的密码@//127.0.0.1:1521/orcl @db/01-prep-exam-system-oracle-init.sql   # 可选：不执行则应用首次启动会自动写入题库
```

> - 脚本只需执行一次；重复执行 `01-prep-exam-system-oracle-init.sql` 会报 `ORA-00955 名称已由现有对象使用`，属正常现象。
> - 若本机没有 `sqlplus`，在本地 DataGrip 配好 Oracle 数据源后打开脚本整体执行即可。
> - 初始化内容包括：15 张表、`admin / 123456`、`teacher / 123456`、`student / 123456` 以及 23 科 1327 道示例题。

4. 记录连接串，后续 `.env` 或 `backend.env` 需要用到：

| 场景 | JDBC URL 写法 |
| --- | --- |
| 使用服务名（推荐） | `jdbc:oracle:thin:@//OracleIP:1521/orcl` |
| 使用 SID | `jdbc:oracle:thin:@//OracleIP:1521:orcl` |

---

## 1. 方案一：Docker Compose 部署（推荐）

### 1.1 安装 Docker（如已安装可跳过）

Ubuntu / Debian：

```bash
curl -fsSL https://get.docker.com | sudo sh
sudo systemctl enable --now docker
docker --version && docker compose version
```

Rocky / AlmaLinux：

```bash
sudo dnf install -y dnf-plugins-core
sudo dnf config-manager --add-repo https://download.docker.com/linux/centos/docker-ce.repo
sudo dnf install -y docker-ce docker-ce-cli containerd.io docker-compose-plugin
sudo systemctl enable --now docker
```

> 国内服务器如拉取 Docker Hub 缓慢，可配置镜像加速器（`/etc/docker/daemon.json` 中设置 `registry-mirrors`），并重启 Docker。

### 1.2 获取代码并配置 `.env`

将项目放到服务器（例如 `/opt/prep-exam-system`，可用 `scp`、`git clone` 等），进入项目根目录：

```bash
cd /opt/prep-exam-system
cp .env.example .env
chmod 600 .env
vi .env
```

**`.env` 关键配置说明：**

| 变量 | 说明 | 示例 |
| --- | --- | --- |
| `WEB_PORT` | 对外访问端口（映射到前端 Nginx 容器 80） | `80` |
| `ORACLE_URL` | Oracle JDBC URL（见 0.2） | `jdbc:oracle:thin:@//192.168.1.20:1521/orcl` |
| `ORACLE_USER` / `ORACLE_PASSWORD` | Oracle 业务用户与密码 | `prep_exam` / `YourStrongPass#2026` |
| `REDIS_PASSWORD` | Redis 密码，默认留空（Redis 仅容器内网访问，未映射宿主机端口） | 留空 |

**Oracle 与当前服务器同机时**：`ORACLE_URL` 可写 `jdbc:oracle:thin:@//host.docker.internal:1521/orcl`（Compose 已加 `host-gateway` 映射）；若连接被拒，说明 Oracle 监听只绑定了 `127.0.0.1`，需把监听地址放开到内网网卡/全部地址，或直接改用 `192.168.x.x` 内网 IP。

### 1.3 启动

```bash
# 方式 A：使用脚本（自动检测 compose 命令并构建启动）
sudo ./deploy/deploy-docker.sh

# 方式 B：直接 docker compose
sudo docker compose up -d --build
```

> - 首次构建需要拉取 Maven/Node/Nginx/JRE 基础镜像并编译前后端，视网络情况约 3~10 分钟。若脚本第一次运行只生成了 `.env` 并退出，修改保存后**再次执行**即可。
> - 密码含特殊字符时：Docker `.env` 中的 `$` 会被 Compose 当作变量引用，建议用单引号包裹整体值（如 `ORACLE_PASSWORD='p@ss$1'`）；裸机 `/etc/prep-exam/backend.env` 为 systemd 格式，含空格或 `#` 时用双引号包裹。

### 1.4 验证

```bash
docker compose ps
# 期望：prep-redis  healthy / prep-backend healthy / prep-frontend Up

docker compose logs -f backend     # 看到 Started PrepExamSystemBackendApplication 表示启动成功
curl -i http://127.0.0.1/                      # 返回 200（前端页面）
curl -s http://127.0.0.1/api/meta/subjects | head -c 200   # 返回 4 个科目的 JSON
```

浏览器访问 `http://服务器IP`（如修改了 `WEB_PORT=8080`，则访问 `http://服务器IP:8080`）。放行防火墙端口（如 Ubuntu `sudo ufw allow 80/tcp`；Rocky `sudo firewall-cmd --permanent --add-service=http && sudo firewall-cmd --reload`）。

- 登录账号（登录后按角色进入不同端）：管理员 `admin / 123456` → 系统概览/用户与角色；教师 `teacher / 123456` → 教学工作台/题库管理/学生学情；学生 `student / 123456` → 学习概览/刷题/模考
- **上线后请立即用管理员登录 → 个人设置修改密码**，并在用户管理中禁用或修改演示学生账号

### 1.5 更新版本 / 常用运维

```bash
# 更新代码后重新构建并滚动重启
git pull                      # 或重新上传代码
sudo ./deploy/deploy-docker.sh

# 日志 / 状态
docker compose logs -f backend
docker compose logs -f frontend
docker compose ps

# 重启 / 停止（不删数据；Oracle 数据在数据库，Redis 榜单数据在卷 prep-redis-data）
docker compose restart backend
docker compose stop
docker compose down

# 清空 Redis 榜单/缓存卷（一般不需要）
docker compose down -v
```

**单独更新后端（Oracle 连接信息变更）**：修改 `.env` 后执行 `docker compose up -d backend`。
**修改前端后端端口 / Nginx 配置**：编辑 `deploy/nginx/default.conf`（容器内 `proxy_pass` 指向 `backend:8088`）或 `docker-compose.yml` 后重新构建 `frontend` 服务。

---

## 2. 方案二：裸机部署（Nginx + systemd）

### 2.1 安装依赖

以 Ubuntu 22.04/24.04 为例：

```bash
# JDK 21、Nginx、Redis
sudo apt update
sudo apt install -y openjdk-21-jdk nginx redis-server

# Node.js 22（用于构建前端，仅构建时需要；Vite 8 要求 22.18+）
curl -fsSL https://deb.nodesource.com/setup_22.x | sudo -E bash -
sudo apt install -y nodejs
node -v && npm -v
```

Rocky / AlmaLinux 9：

```bash
sudo dnf install -y java-21-openjdk-devel nginx redis
sudo systemctl enable --now nginx redis
curl -fsSL https://rpm.nodesource.com/setup_22.x | sudo bash -
sudo dnf install -y nodejs
```

> 安装完成后执行 `java -version` 确认 ≥21；如系统同时有多个 JDK，请 `export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64`（按实际路径）后再运行部署脚本。

启动 Redis 并开启自启：`sudo systemctl enable --now redis-server`（Rocky 为 `redis` 服务名 `redis`）。如 Redis 设置了密码，需同步填写到 `/etc/prep-exam/backend.env` 的 `REDIS_PASSWORD`。

### 2.2 首次部署

```bash
cd /opt/prep-exam-system
# 上传/拉取项目代码后
sudo ./deploy/deploy-baremetal.sh
```

脚本会依次完成：

1. 校验 JDK 21 与 Node 版本；构建后端可执行 jar（`backend/.../target/`）与前端静态资源（`frontend/dist/`）
2. 安装产物：后端 jar → `/opt/prep-exam/`（运行用户 `prepexam`），前端 → `/var/www/prep-exam/`
3. 安装 systemd 服务 `/etc/systemd/system/prep-exam-backend.service`
4. 安装 Nginx 站点 `/etc/nginx/conf.d/prep-exam.conf`，并将发行版自带的 `default` 站点备份停用，随后执行 `nginx -t`
5. 首次运行会生成 `/etc/prep-exam/backend.env` 模板并**暂停启动后端**，提示你填写 Oracle/Redis 配置

按提示编辑配置并启动：

```bash
sudo vi /etc/prep-exam/backend.env
# 至少填写：ORACLE_URL / ORACLE_USER / ORACLE_PASSWORD

sudo systemctl start prep-exam-backend
sudo systemctl status prep-exam-backend --no-pager
sudo systemctl enable --now nginx
sudo nginx -t && sudo nginx -s reload
```

> 以后再次执行 `sudo ./deploy/deploy-baremetal.sh` 时配置已存在，脚本会自动重启后端并重载 Nginx。
> 如果只想复用上次的构建产物、跳过 Maven/Node 构建，可执行：`sudo ./deploy/deploy-baremetal.sh --skip-build`。

### 2.3 验证

```bash
curl -i http://127.0.0.1/                              # 前端 200
curl -s http://127.0.0.1/api/meta/subjects | head -c 200   # 4 个科目的 JSON
sudo journalctl -u prep-exam-backend -n 100 --no-pager
```

**防火墙**：

```bash
# Ubuntu ufw
sudo ufw allow 80/tcp

# Rocky / AlmaLinux firewalld
sudo firewall-cmd --permanent --add-service=http && sudo firewall-cmd --reload
```

**SELinux（Rocky/Alma/开启 SELinux 的环境必看）**：Nginx 反向代理到本机 8088 需要额外授权：

```bash
sudo setsebool -P httpd_can_network_connect 1
sudo restorecon -Rv /var/www/prep-exam
```

**Oracle 与后端同机时** `/etc/prep-exam/backend.env` 可直接填 `jdbc:oracle:thin:@//127.0.0.1:1521/orcl`。

### 2.4 更新 / 运维

```bash
cd /opt/prep-exam-system && git pull        # 或重新上传代码
sudo ./deploy/deploy-baremetal.sh           # 自动构建 + 覆盖产物 + 重启服务
sudo ./deploy/deploy-baremetal.sh --skip-build

sudo systemctl restart prep-exam-backend
sudo systemctl status prep-exam-backend
sudo journalctl -u prep-exam-backend -f
```

文件位置速查：

| 内容 | 路径 |
| --- | --- |
| 后端 jar | `/opt/prep-exam/prep_exam_system_backend-1.0.0.jar` |
| 后端环境变量 | `/etc/prep-exam/backend.env`（权限 600） |
| 前端静态文件 | `/var/www/prep-exam/` |
| systemd 服务 | `/etc/systemd/system/prep-exam-backend.service` |
| Nginx 站点配置 | `/etc/nginx/conf.d/prep-exam.conf` |

---

## 3. 配置 HTTPS 与域名（可选）

- **裸机方案**：域名解析到服务器后执行 `sudo apt install -y certbot python3-certbot-nginx && sudo certbot --nginx -d exam.example.com`，Certbot 会自动改写 Nginx 配置并续期；前端使用相对路径 `/api`，无需修改代码。
- **Docker 方案**：容器 Nginx 不方便直接跑 Certbot，推荐让宿主机 Nginx 终止 HTTPS 再转发到容器：
  1. `.env` 中设置 `WEB_PORT=127.0.0.1:8080`，`docker compose up -d` 后仅监听本机；
  2. 宿主机 Nginx 配置 `server_name exam.example.com;`，`proxy_pass http://127.0.0.1:8080;`（保留 `/api` 路径），用 Certbot 申请证书。

---

## 4. 安全与生产检查清单

- [ ] 修改 `admin` 默认密码，并禁用/改密演示学生 `student` 账号
- [ ] Oracle 业务账号使用强密码；1521 端口仅对应用服务器/内网开放
- [ ] 仅暴露 80/443；不要将 8088、6379 映射到公网
- [ ] `.env` 与 `/etc/prep-exam/backend.env` 权限设为 `600`，不要提交到 Git
- [ ] 如需 Redis 密码：Docker 方案在 `docker-compose.yml` 中将 redis 启动命令改为 `["redis-server","--appendonly","yes","--requirepass","你的密码"]` 并在 `.env` 设置 `REDIS_PASSWORD`；裸机方案在 Redis 配置 `requirepass` 并填入 `backend.env`
- [ ] 定期备份 Oracle 业务数据（系统数据全部在 Oracle，Redis 仅缓存与周榜单）
- [ ] 配置日志轮转：后端日志默认输出到 journald（裸机）或 Docker json-file（建议在 `/etc/docker/daemon.json` 配置 `log-opts` 限制大小）

---

## 5. 常见问题排查

| 现象 | 排查方向 |
| --- | --- |
| 页面打不开 / 502 Bad Gateway | 后端未启动或启动失败：Docker 看 `docker compose logs backend`，裸机看 `journalctl -u prep-exam-backend -n 100`；常见原因是 Oracle 连接串/账号密码错误、`ORA-12505`（服务名与 SID 用混）、`ORA-00942`（未执行建表脚本） |
| 后端日志 `Unable to connect to Redis` | Redis 未启动或密码不一致。Docker 方案确认 `prep-redis` healthy 且 `REDIS_HOST=redis`（compose 已配）；裸机确认 `redis-cli ping` 返回 PONG、`backend.env` 里 `REDIS_HOST=127.0.0.1`。注：Redis 异常时缓存会自动降级本地内存，但建议修复 |
| 容器内连不上宿主机 Oracle | 确认 Oracle 监听绑定地址不是仅 `127.0.0.1`；改用 `host.docker.internal` 或服务器内网 IP；检查宿主机防火墙允许 Docker 网段访问 1521；可执行 `docker compose exec backend bash -c 'cat < /dev/null > /dev/tcp/OracleIP/1521' && echo ok` 测试端口 |
| `ORA-12505: TNS:listener does not currently know of SID given in connect descriptor` | URL 把服务名写成了 SID 或反之：`@//IP:1521/orcl` 是服务名，`@//IP:1521:orcl` 是 SID，按 `lsnrctl status` 输出修改 |
| 前端刷新子路由 404 | 确认使用的是项目提供的 Nginx 配置（已包含 `try_files $uri $uri/ /index.html;`），不要用 Nginx 默认站点 |
| 登录后立即跳回登录页 | 检查浏览器是否禁用 localStorage、是否通过 HTTPS 访问但混用 HTTP、后端系统时间是否严重偏差（影响 Sa-Token 过期判断） |
| 登录提示账号被禁用 | 管理员在「用户管理」中禁用了该账号；用 `admin` 登录重新启用 |
| 首次 Docker 构建很慢 / 失败 | 国内网络拉取基础镜像或 Maven/npm 依赖慢：配置 Docker 镜像加速、Maven 阿里云镜像（`~/.m2/settings.xml` 或构建机缓存）与 npm 镜像 `npm config set registry https://registry.npmmirror.com` |
| 裸机 Node 版本过低导致前端构建报错 | 项目 `frontend/package.json` 要求 Node `^22.18.0 || >=24.12.0`，请升级 Node 后重跑脚本 |
| Docker 构建报 `npm ci` 需要 lock 文件 | 确认 `frontend/package-lock.json` 已随代码上传 |

---

## 6. 部署相关文件一览

| 文件 | 用途 |
| --- | --- |
| `.env.example` | Docker Compose 环境变量模板（复制为 `.env`） |
| `docker-compose.yml` | 编排 Redis、后端、前端（Nginx）三个容器 |
| `deploy/docker/backend.Dockerfile` | 后端多阶段构建（Maven → JRE 21） |
| `deploy/docker/frontend.Dockerfile` | 前端多阶段构建（Node 22 → Nginx） |
| `deploy/nginx/default.conf` | 前端容器内 Nginx 配置（静态资源 + `/api` 反代） |
| `deploy/nginx/prep-exam.baremetal.conf` | 裸机宿主机 Nginx 站点配置 |
| `deploy/backend.env.example` | 裸机后端环境变量模板（复制为 `/etc/prep-exam/backend.env`） |
| `deploy/systemd/prep-exam-backend.service` | 裸机 systemd 服务单元 |
| `deploy/deploy-docker.sh` | Docker Compose 一键部署/更新脚本 |
| `deploy/deploy-baremetal.sh` | 裸机构建 + 安装 + 服务/站点配置脚本（支持 `--skip-build`） |
| `db/01-prep-exam-system-oracle-init.sql`、`db/01-prep-exam-system-oracle-init.sql` | Oracle 11g 建表与初始数据脚本 |
