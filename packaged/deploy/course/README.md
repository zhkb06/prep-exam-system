# 基于《运维考核答题复习资料》的部署方案（专升本智能备考系统）

这份文档把 `D:/76540/Desktop/运维考核答题复习资料` 中学到的知识点直接对应到本项目的 Linux 部署上，方便按课程习惯操作、也方便考核时讲清楚每一步。

## 一、复习资料 ↔ 本次部署对应关系

| 复习资料 | 在本项目部署中的用法 |
| --- | --- |
| `01.Ubuntu安装与基本使用`、`05.Ubuntu包管理工具(apt)` | 安装 JDK 21、Nginx、Docker、Node.js；`apt update/install` 管理软件 |
| `02.Ubuntu安装Docker`、`03.Docker应用基础`、`01.Docker拉取Redis`、`Redis-Stack实操案例` | Docker 镜像加速、`docker pull`、`docker run/compose`、端口映射、数据卷、`restart` 策略、Redis Stack 的 `REDIS_ARGS`（密码 + `--maxmemory 512mb` + `allkeys-lru`） |
| `01.用户管理`、`Docker拉取Oracle11g XE`（较新）及 `2.2.Docker拉取wnameless_oracle-xe-11g-r2`（旧版） | 推荐用较新资料中的 `gvenzl/oracle-xe:11` 启动 Oracle 11g XE：端口 `1521`、`SID=XE`、管理员 `system`、密码由 `ORACLE_PASSWORD` 环境变量指定、`--shm-size=1g`、数据卷持久化；日志出现 `DATABASE IS READY TO USE!` 才算就绪。旧版 `wnameless` 默认密码固定 `system/oracle`，本项目默认不采用，原因见下方说明 |
| `SpringBoot 4 + MyBatis + Oracle11g` | 后端 JDK 21 + Spring Boot 4 可执行 jar；连接串使用课程写法：`jdbc:oracle:thin:@服务器IP:1521:XE`（SID 写法） |
| `01.进程管理`、`03.Nginx+反向代理配置`（systemd 部分） | 用 systemd 托管后端 jar（`User`、`WorkingDirectory`、`ExecStart`、`Restart`、`daemon-reload`、`enable --now`），比 `nohup` 更适合生产 |
| `02.Nginx+部署前端项目`、`Nginx+部署前后端分离项目` | 前端 `npm run build` 得 `dist` 放到 `/var/www/...`；Nginx `location /` 静态托管 + `try_files $uri $uri/ /index.html;`；`location /api/` 反向代理到后端 `127.0.0.1:8088` |
| `06.用户与组管理`、`目录与文件的权限和归属` | 按资料 systemd 服务以 `www-data` 运行 jar；静态目录与 jar 属主 `www-data:www-data`；目录 755、文件 644、环境变量文件 600 |
| `05.防护墙和主机名的设置`、`Ubuntu安装配置Nginx` | `sudo ufw allow 80/tcp` 放行前端；`nginx -t` 检查配置；`sudo nginx -s reload` 或 `systemctl reload nginx` 平滑重载 |
| `02.Shell脚本（Ubuntu+环境）`、`04.运维方向+Shell实操题` | 项目自带的 `deploy/deploy-baremetal.sh`、`deploy/deploy-docker.sh` 可读可改（版本检查、构建、安装、systemd、Nginx） |
| `Ansible基础命令及模块操作`、`Ansible的剧本编写`（选学） | 若要求批量部署多台机器，可把 `deploy/` 里的复制/模板/服务操作改写成 Ansible `playbook`（模块：`apt`、`copy`、`template`、`systemd`、`ufw`） |

> 本项目没有用到：Tomcat（Spring Boot jar 内置 Tomcat）、达梦 DM8 / 人大金仓 KES（当前技术选型是 Oracle 11g）、数据迁移与 Oracle 存储过程（业务由 MyBatis-Plus 实现，无需调用存储过程）。考核时被问到可直接这样解释。

> 如果想少敲命令，项目里已有自动化脚本 `deploy/deploy-baremetal.sh`（自动完成下面步骤 3~5，但运行用户是专用 `prepexam`、安装路径是 `/opt/prep-exam` + `/var/www/prep-exam`、Nginx 用 `/etc/nginx/conf.d`——与本文手动的课程资料风格二选一，不要混用）。
>
> **为什么选 `gvenzl/oracle-xe:11` 而不是 `wnameless/oracle-xe-11g-r2`**：资料里两版都有——`2.2` 用 wnameless（管理员密码固定 `system/oracle`，无法用环境变量改）；而 `01.用户管理` 与 `2.1.Docker拉取Oracle11g XE` 用 `gvenzl/oracle-xe:11`，支持 `ORACLE_PASSWORD` 自定义管理员密码、有 `DATABASE IS READY TO USE!` 就绪日志，也便于与建用户/配额练习衔接。因此本方案统一选 gvenzl；如你班里必须用 wnameless，把 compose 的 image 换回 `wnameless/oracle-xe-11g-r2`、去掉 `ORACLE_PASSWORD`/`ORACLE_CHARACTERSET`，DataGrip 用 `system/oracle` 登录即可。

---

## 二、推荐方案：混合部署（最贴合课程资料）

**架构**：Oracle 11g XE（Docker）+ Redis Stack（Docker）→ 后端 jar（systemd）→ Nginx（宿主机：静态 dist + `/api/` 反向代理）。  
这能同时展示复习资料里的 Docker、Oracle、Redis、systemd、Nginx 前后端分离、权限、防火墙全部知识点。

### 步骤 0：服务器准备（Ubuntu 22.04/24.04 为例）

```bash
# Docker + Compose 插件
sudo apt update
sudo apt install -y docker.io docker-compose-v2 || sudo apt install -y docker.io docker-compose-plugin

# JDK 21、Nginx、构建前端的 Node.js 22
sudo apt install -y openjdk-21-jdk nginx
curl -fsSL https://deb.nodesource.com/setup_22.x | sudo -E bash -
sudo apt install -y nodejs
# 验证
java -version && node -v && npm -v && nginx -v && docker --version && docker compose version
```

> **资源与磁盘**（对应 `02.磁盘管理`、`06.VMware扩容虚拟磁盘`）：Oracle XE 镜像解压约 3GB、首次建库/数据卷约 1~2GB，Redis + Docker 镜像 + Node 构建缓存 + 日志合计建议预留 **≥20GB** 磁盘、内存 **≥4GB**（Oracle 容器 `mem_limit: 2g`，构建时前后端同时跑较吃内存）。用 `df -h`、`free -h` 检查；不够按资料 `growpart /dev/sda 3` + `resize2fs /dev/sda3` 扩容。

Docker 国内镜像加速（同课程 Docker 资料）：

```bash
sudo vim /etc/docker/daemon.json
```

```json
{
  "registry-mirrors": [
    "https://docker.1panel.live",
    "https://hub.rat.dev",
    "https://docker.m.daocloud.io",
    "https://docker.mirrors.ustc.edu.cn"
  ]
}
```

```bash
sudo systemctl daemon-reload
sudo systemctl restart docker
```

### 步骤 1：启动 Oracle 11g XE 与 Redis Stack（Docker）

项目已按课程资料准备好 `deploy/course/docker-compose.course.yml`（只启动其中两个数据库服务）：

```bash
cd prep-exam-system
cp deploy/course/.env.example deploy/course/.env
vim deploy/course/.env
# 至少确认：
#   ORACLE_SYSTEM_PASSWORD=123456   → Oracle 管理员 system 的密码（首次启动写入）
#   ORACLE_PASSWORD=123456            → 业务用户 prep_exam 的密码（DataGrip 建用户/backend.env 用）
#   REDIS_PASSWORD=123456            → Redis Stack 的 requirepass 密码（backend.env 用）
# （密码可自行改，但同一密码在 DataGrip、backend.env、Compose 中必须保持一致）

# 先只启动数据库两个容器
sudo docker compose -f deploy/course/docker-compose.course.yml --env-file deploy/course/.env up -d oracle11g redis-stack

# 查看容器（等到 oracle11g 初始化完成，约 30~90 秒）
sudo docker ps
sudo docker logs -f oracle11g        # 看到 DATABASE IS READY TO USE! 即就绪（首次约 1~3 分钟），Ctrl+C
```

> **如果提示 `Conflict. The container name "/oracle11g" is already in use by container ...`**：说明这台 Ubuntu 之前做课程练习时已经有一个运行中的 `oracle11g`（`gvenzl/oracle-xe:11`，1521 端口已映射）。**不要删除或重命名它**，直接复用：
>
> ```bash
> # 只启动 Redis；不要把 oracle11g 服务加进来
> sudo docker compose -f deploy/course/docker-compose.course.yml --env-file deploy/course/.env up -d redis-stack
> # 查看旧容器的管理员密码（本机查看，不要外传），用于下一步 DataGrip 的 system 登录
> sudo docker inspect oracle11g --format '{{range .Config.Env}}{{println .}}{{end}}' | grep -E '^ORACLE_(PASSWORD|CHARACTERSET)='
> ```
>
> 之后照常进行「步骤 2」：DataGrip 用 `system` + 旧容器的 `ORACLE_PASSWORD` 登录，建 `prep_exam` 并执行 `01-prep-exam-system-oracle-init.sql` 即可。旧容器里已有的其它练习用户（scott/tiger 等）不受影响；新建的 `prep_exam` 用户与表对它们互不干扰。
> Compose 刚才创建的 `prep-oracle-data` 卷是空的，未使用不影响；`prep-redis-data` 保留给 Redis 使用。

检查 Redis Stack（课程资料里的 6379 端口 + 8001 可视化面板）：

```bash
sudo docker exec -it redis-stack redis-cli -a 123456 ping   # 返回 PONG
# 浏览器打开 http://服务器IP:8001 （默认只监听 127.0.0.1；如需外部访问把 .env 里 REDIS_BIND_IP 改 0.0.0.0 后重新 up -d）
```

> Oracle 镜像信息（`gvenzl/oracle-xe:11`，同资料 `Docker拉取Oracle11g XE`）：`SID=XE`、端口 `1521`、管理员 `system`（密码为 `.env` 的 `ORACLE_SYSTEM_PASSWORD=123456`，不是 wnameless 的 `oracle`）；`sys / 同密码 as sysdba`。容器内存限制 `mem_limit: 2g`、`shm_size: 1g`（不加 shm 会启动失败），字符集 `AL32UTF8`，数据保存在卷 `prep-oracle-data`。
>
> 若 DataGrip 在本机 Windows 上、且服务器开启了 `ufw`，需要从实验网放行 1521：`sudo ufw allow from 192.168.41.0/24 to any port 1521 proto tcp`（网段按实际改）；或者干脆用 SSH 隧道连接 `127.0.0.1:1521`。

### 步骤 2：用 DataGrip 创建业务用户并执行建表脚本

1. DataGrip 新建 **Oracle** 数据源：
   - Host：`服务器IP`；Port：`1521`
   - 连接方式选择 **SID**：`XE`（不是 Service name；若选 Service name 填 `XE` 也可）
   - 用户：`system`，密码：`123456`（与 `.env` 的 `ORACLE_SYSTEM_PASSWORD` 一致）
2. 打开 Query Console 创建业务用户（对应 `01.用户管理`、`Oracle用户管理练习题`）：

```sql
CREATE USER prep_exam IDENTIFIED BY "123456"
  DEFAULT TABLESPACE USERS QUOTA UNLIMITED ON USERS
  TEMPORARY TABLESPACE TEMP;
GRANT CONNECT, RESOURCE TO prep_exam;
```

> - **`QUOTA UNLIMITED ON USERS` 不能省**：资料明确提醒“不分配配额，用户能登录但无法建表（ORA-01950）”；`CONNECT` + `RESOURCE` 已包含登录、建表、索引、序列、视图、触发器等开发权限。
> - Oracle 11g 密码说明：统一使用教学演示口令 `123456`；因以数字开头，建用户/改密时必须用双引号包裹（如 `CREATE USER prep_exam IDENTIFIED BY "123456"`），DataGrip 与 `backend.env` 中密码保持一致即可。
> - 若提示 `ORA-01920 用户名已存在`，说明之前建过，直接下一步即可（如需重置密码：`ALTER USER prep_exam IDENTIFIED BY "123456";`）。

3. 再新建一个数据源：用户 `prep_exam`、密码 `123456`，SID `XE`。
4. 打开 `db/01-prep-exam-system-oracle-init.sql`，选中整个文件执行（建 14 张表，含通知公告）。
5. 可选：打开 `db/01-prep-exam-system-oracle-init.sql` 整体执行（写入 3 个账号 + 23 科 1327 题）。  
   若不执行数据脚本也可以：后端首次启动发现题库为空会自动写入同样的账号与题库。

### 步骤 3：构建并部署后端（jar + systemd）

```bash
# 1) 构建（需 JDK 21；也可在本地 Windows 构建后把 jar 上传到服务器）
cd prep-exam-system/backend/prep_exam_system_backend
bash ./mvnw -B -DskipTests package
# 产物：target/prep_exam_system_backend-1.0.0.jar

# 2) 创建课程风格目录并上传 jar（对应资料“目录准备 & 授权”）
cd ../..
sudo mkdir -p /var/www/prep-exam-demo
sudo chmod 755 /var/www/prep-exam-demo
sudo cp backend/prep_exam_system_backend/target/prep_exam_system_backend-1.0.0.jar \
        /var/www/prep-exam-demo/prep-exam-server.jar
sudo chmod 644 /var/www/prep-exam-demo/prep-exam-server.jar
# 3) 归属 Nginx 用户 www-data（与资料 systemd 单元 User=www-data 保持一致）
sudo chown -R www-data:www-data /var/www/prep-exam-demo
```

编写环境变量文件 `/etc/prep-exam/backend.env`（Oracle 连接用课程里的 **SID 写法**，密码与 `.env` 保持一致）：

```bash
sudo mkdir -p /etc/prep-exam
sudo tee /etc/prep-exam/backend.env >/dev/null <<'EOF'
SERVER_ADDRESS=127.0.0.1
SERVER_PORT=8088
ORACLE_URL=jdbc:oracle:thin:@127.0.0.1:1521:XE
ORACLE_USER=prep_exam
ORACLE_PASSWORD=123456
REDIS_HOST=127.0.0.1
REDIS_PORT=6379
REDIS_PASSWORD=123456
REDIS_DATABASE=0
EOF
sudo chmod 600 /etc/prep-exam/backend.env
```

编写并启动 systemd 服务（对应资料 `03.Nginx+反向代理配置` 中 systemd 托管 jar）：

```bash
sudo tee /etc/systemd/system/prep-exam-backend.service >/dev/null <<'EOF'
[Unit]
Description=Prep Exam System Backend (SpringBoot 4 / Oracle 11g XE / Redis Stack)
After=network-online.target docker.service
Wants=network-online.target

[Service]
Type=simple
User=www-data
Group=www-data
WorkingDirectory=/var/www/prep-exam-demo
EnvironmentFile=/etc/prep-exam/backend.env
ExecStart=/usr/bin/java -Xms256m -Xmx512m -Duser.timezone=Asia/Shanghai -jar /var/www/prep-exam-demo/prep-exam-server.jar
SuccessExitStatus=143
Restart=on-failure
RestartSec=5

[Install]
WantedBy=multi-user.target
EOF

sudo systemctl daemon-reload
sudo systemctl enable --now prep-exam-backend
sudo systemctl status prep-exam-backend --no-pager
sudo journalctl -u prep-exam-backend -n 80 --no-pager
```

**先验证后端自身可访问**（对应资料要求：先 `curl` 本机后端，通了再配 Nginx）：

```bash
curl -s http://127.0.0.1:8088/api/meta/subjects | head -c 200
# 返回 4 个科目的 JSON 即成功；若报错看 journalctl，常见是 ORACLE_URL/账号密码不对或未执行 01-prep-exam-system-oracle-init.sql
```

### 步骤 4：构建前端 dist 并放到 `/var/www`

```bash
cd prep-exam-system/frontend
npm ci
npm run build                      # 生成 frontend/dist
cd ..

sudo mkdir -p /var/www/prep-exam-demo/prep-exam-front
sudo cp -r frontend/dist/. /var/www/prep-exam-demo/prep-exam-front/
# Nginx 以 www-data 运行，目录 755、文件 644，归属必须正确（否则 403）
sudo chown -R www-data:www-data /var/www/prep-exam-demo/prep-exam-front
sudo find /var/www/prep-exam-demo/prep-exam-front -type d -exec chmod 755 {} +
sudo find /var/www/prep-exam-demo/prep-exam-front -type f -exec chmod 644 {} +
```

### 步骤 5：配置 Nginx 站点（sites-available + 软链接）

项目已准备好课程资料风格的站点文件 `deploy/course/nginx-site.conf`：

```bash
sudo cp deploy/course/nginx-site.conf /etc/nginx/sites-available/prep-exam
# 启用站点（软链接）
sudo ln -sf /etc/nginx/sites-available/prep-exam /etc/nginx/sites-enabled/prep-exam

# 若系统自带 default 站点占着 80，先移走（可随时恢复）
if [ -e /etc/nginx/sites-enabled/default ]; then sudo mv /etc/nginx/sites-enabled/default /etc/nginx/sites-enabled/default.disabled; fi

# 检查语法 + 平滑重载
sudo nginx -t
sudo systemctl reload nginx        # 或 sudo nginx -s reload

# 防火墙放行 80（与资料一致的两种写法任选其一）
sudo ufw allow 'Nginx HTTP'      # 或 sudo ufw allow 80/tcp
sudo ufw status
```

配置要点（对应 `Nginx+部署前后端分离项目` 资料）：

- `root /var/www/prep-exam-demo/prep-exam-front;`
- `location / { try_files $uri $uri/ /index.html; }` —— 解决 Vue Router history 模式刷新 404；
- `location /api/ { proxy_pass http://127.0.0.1:8088; ... }` —— `proxy_pass` **末尾不写斜杠**，保留 `/api` 前缀转发给 Spring Boot；
- `proxy_set_header Host/X-Real-IP/X-Forwarded-For/X-Forwarded-Proto` 传递真实客户端信息。

### 步骤 6：验证与使用

```bash
# 服务器本机验证
curl -I http://127.0.0.1/                             # 前端页面 200
curl -s http://127.0.0.1/api/meta/subjects | head -c 120   # 经 Nginx 反代到后端成功

# 查看状态/日志
sudo systemctl status prep-exam-backend nginx --no-pager
sudo journalctl -u prep-exam-backend -f
sudo tail -f /var/log/nginx/access.log /var/log/nginx/error.log
sudo docker ps
```

浏览器访问 `http://服务器IP`：

- 管理员：`admin / 123456`（系统概览、用户与角色管理）
- 教师：`teacher / 123456`（教学工作台、题库管理、学生学情）
- 学生：`student / 123456`（学习概览、刷题、模考、错题本等）
- 上线后记得在个人设置修改管理员密码

---

## 三、备选方案：四个容器一键部署（课程 Docker Compose 进阶）

如果想让 Oracle XE、Redis Stack、后端、前端都由 Docker Compose 管理，直接用 `deploy/course/docker-compose.course.yml`（已包含 4 个服务，镜像构建复用 `deploy/docker/*.Dockerfile`）：

```bash
cd prep-exam-system
cp deploy/course/.env.example deploy/course/.env
vim deploy/course/.env             # 改密码等

# 1) 先启动数据库
sudo docker compose -f deploy/course/docker-compose.course.yml --env-file deploy/course/.env up -d oracle11g redis-stack

# 2) 按「步骤 2」用 DataGrip 创建 prep_exam 用户并执行 db/01-prep-exam-system-oracle-init.sql（可选 01-prep-exam-system-oracle-init.sql）

# 3) 再启动后端与前端（首次会构建镜像，耐心等待）
sudo docker compose -f deploy/course/docker-compose.course.yml --env-file deploy/course/.env up -d --build

sudo docker compose -f deploy/course/docker-compose.course.yml --env-file deploy/course/.env ps
sudo docker compose -f deploy/course/docker-compose.course.yml --env-file deploy/course/.env logs -f backend
```

- 容器间通过 Docker 网络 `prep-course-net` 互通：后端连接 `jdbc:oracle:thin:@oracle11g:1521:XE`，Redis 主机名 `redis-stack`，无需写宿主机 IP；
- `frontend` 容器内 Nginx 已配置 `/api/` → `http://backend:8088`，对外只暴露 `${WEB_PORT:-80}`；
- 如果后端先于 Oracle 初始化完成启动，`restart: unless-stopped` 会自动重启，等表建好后自动恢复；用 `logs backend` 可确认。

---

## 三点五、按资料可选加配（HTTPS / 限流 / 负载均衡 / Ansible）

以下都在基本功能跑通后再加，考到哪项就加哪项：

1. **HTTPS 加密（对应 `Nginx实现https加密`）**：

```bash
sudo mkdir -p /etc/nginx/ssl
sudo openssl req -x509 -nodes -days 365 -newkey rsa:2048 \
  -keyout /etc/nginx/ssl/server.key -out /etc/nginx/ssl/server.crt \
  -subj "/CN=服务器IP"
sudo chmod 600 /etc/nginx/ssl/server.key
sudo ufw allow 443/tcp
```

站点里把 `listen 80;` 改为 `listen 443 ssl;` 并加上 `ssl_certificate /etc/nginx/ssl/server.crt;`、`ssl_certificate_key /etc/nginx/ssl/server.key;`、`ssl_protocols TLSv1.2 TLSv1.3;`，另建一个 80 的 server 做 `return 301 https://$host$request_uri;`，再 `nginx -t && systemctl reload nginx`。

2. **限流（对应 `Nginx实现限流`）**：在 `/etc/nginx/nginx.conf` 的 `http { }` 内加：

```nginx
limit_req_zone $binary_remote_addr zone=req_zone:10m rate=2r/s;
limit_conn_zone $binary_remote_addr zone=conn_zone:10m;
```

站点 `location /api/ { ... }` 里加 `limit_req zone=req_zone burst=5 nodelay; limit_conn conn_zone 10; limit_req_status 429; limit_conn_status 429;`，`nginx -t` 后重载；压力测试用 `ab -n 20 -c 5 http://服务器IP/api/meta/subjects` 观察 429。

3. **负载均衡（对应 `Nginx负载均衡配置`）**：在另一目录再放一份 jar，用 `java -jar prep-exam-server.jar --server.port=8089` 启动第二个后端实例（同库同 Redis 即可，注意设置同一个 `SPRING_PROFILES_ACTIVE` 外的环境变量、用 `--args` 或另一份 env 覆盖端口）。Nginx 站点 `server {}` 前加 `upstream backend_server { server 127.0.0.1:8088; server 127.0.0.1:8089; }`（可加 `weight=`、`ip_hash`、`max_fails/fail_timeout` 等策略），并把 `location /api/` 里的 `proxy_pass http://127.0.0.1:8088;` 改为 `proxy_pass http://backend_server;`（不带 URI 时原样保留 `/api/` 前缀和查询参数），`nginx -t && systemctl reload nginx`。

4. **Ansible 批量部署（对应 Ansible 基础/Playbook）**：把"上传 dist/jar → 渲染 Nginx 配置 → 拷贝 systemd 服务 → `systemctl` 启动"改写为 playbook 的 `copy/template/systemd/apt` 模块即可；单台实验机直接按本文学习手工命令即可，不必强上 Ansible。

---

## 四、常见问题（按资料知识点排查）

| 现象 | 原因 / 处理 |
| --- | --- |
| DataGrip 连不上 Oracle 11g | 确认 `docker ps` 里 `oracle11g` 在运行且已初始化完成；端口映射 `1521:1521`；主机防火墙放行 1521（仅内网/实验网）；提醒：XE 用 SID `XE`，不是 `orcl` |
| 后端报 `ORA-12505` | 连接串服务名/SID 写混：课程 XE 镜像应写 `jdbc:oracle:thin:@IP:1521:XE`（SID）或 `@//IP:1521/XE`（服务名） |
| 后端报 `ORA-00942: 表或视图不存在` | 没有在 `prep_exam` 用户下执行 `db/01-prep-exam-system-oracle-init.sql`，或连接到了别的用户 |
| 后端报 `ORA-01017: invalid username/password` | DataGrip 创建 `prep_exam` 时的密码与 `/etc/prep-exam/backend.env` 中 `ORACLE_PASSWORD` 不一致（注意双引号密码大小写）；DataGrip 管理员 `system` 的密码是 `.env` 的 `ORACLE_SYSTEM_PASSWORD`（不是旧镜像的 `oracle`） |
| DataGrip 建表报 `ORA-01950: 对表空间 'USERS' 无权限` | 建用户时漏了 `QUOTA UNLIMITED ON USERS`（资料 01.用户管理 强调的坑）；执行 `ALTER USER prep_exam QUOTA UNLIMITED ON USERS;` 或重新按上文 SQL 创建 |
| Redis 报 `NOAUTH` / `WRONGPASS` | Redis Stack 用 `REDIS_ARGS` 里的 `--requirepass` 启动了密码，而 `backend.env` 里没填或填错 `REDIS_PASSWORD` |
| 浏览器打开 502 Bad Gateway | 后端没起来：`systemctl status prep-exam-backend`、`journalctl -u prep-exam-backend -n 100`；先用 `curl http://127.0.0.1:8088/api/meta/subjects` 验证后端 |
| 打开页面 403 Forbidden | 静态目录权限/属主不对：`chown -R www-data:www-data /var/www/prep-exam-demo/prep-exam-front`，目录 755、文件 644 |
| 首页能开，刷新 `/practice` 等路由 404 | Nginx `location /` 缺 `try_files $uri $uri/ /index.html;`（使用项目提供的配置即可） |
| 接口正常但页面样式丢失/白屏 | `dist` 没放完整，或浏览器缓存；确认 `/var/www/prep-exam-demo/prep-exam-front/index.html` 与 `assets/` 都在 |
| `nginx -t` 报错 | 检查配置括号、末尾分号；站点必须在 `/etc/nginx/sites-enabled/` 有软链接 |
| 80 端口访问不了 | `sudo ufw allow 80/tcp`；云服务器还需在安全组放行 80 |
| `docker compose up` 报 `Conflict. The container name "/oracle11g" is already in use` | 已有课程练习的 Oracle 容器占用 1521：**不要删除旧容器**；只 `up -d redis-stack`，复用旧 oracle11g 建 `prep_exam` 用户；如确实要一个全新独立实例，先 `docker rename oracle11g oracle11g-old && docker stop oracle11g-old` 再启动新 oracle11g（旧数据卷仍在，可换端口再启动旧实例取数据） |
| 8088 被占用 | 修改 `/etc/prep-exam/backend.env` 的 `SERVER_PORT`，同步改 Nginx 配置中 `proxy_pass` 端口并 `nginx -s reload`，然后 `systemctl restart prep-exam-backend` |
| 需要 HTTPS / 负载均衡 / 限流 | 对应资料 `Nginx实现https加密`、`Nginx+负载均衡配置`、`Nginx+实现限流`：在站点配置中加 `ssl_certificate`、`upstream` 多 `server`、`limit_req_zone/limit_req` 即可，本项目前端用相对 `/api`，无需改代码 |

---

## 五、考核时的一段话说明（可直接背）

> 我把项目拆成四层：数据层用资料 `Docker拉取Oracle11g XE` 的 `gvenzl/oracle-xe:11` 容器跑 Oracle 11g XE（`--shm-size=1g`、1521、SID=XE、`ORACLE_PASSWORD` 指定 system 密码），等日志出现 `DATABASE IS READY TO USE!` 后，用 DataGrip 以 `system` 登录建 `prep_exam` 用户（`DEFAULT TABLESPACE USERS QUOTA UNLIMITED ON USERS`，授予 `CONNECT, RESOURCE`）并执行 `01-prep-exam-system-oracle-init.sql`；缓存层用 `redis/redis-stack` 容器（`--requirepass` + `--maxmemory 512mb --maxmemory-policy allkeys-lru`，8001 控制台），后端通过 `REDIS_HOST/REDIS_PASSWORD` 连接；应用层用 JDK 21 打包 Spring Boot 4 可执行 jar，按资料用 systemd 托管（`User=www-data`、`Restart=on-failure`、`SuccessExitStatus=143`、日志进 journald）；前端 `npm run build` 的 dist 放 `/var/www/prep-exam-demo/prep-exam-front`（`www-data` 属主、目录 755/文件 644），Nginx 用 `sites-available` 建站并软链到 `sites-enabled`，`location /` 用 `try_files $uri $uri/ /index.html`，`location /api/` 反向代理到 `127.0.0.1:8088` 并透传 `Host/X-Real-IP/X-Forwarded-For/X-Forwarded-Proto`，最后 `nginx -t` 校验、`systemctl reload nginx` 平滑重载、`ufw allow 'Nginx HTTP'` 放行。验证时先 `curl 127.0.0.1:8088/api/meta/subjects` 确认后端，再访问 `http://服务器IP` 登录，教师账号进入教学工作台/题库管理/学生学情，管理员账号进入系统概览/用户与角色，三端菜单与接口按角色隔离。
