# Ubuntu 部署准备与操作清单（专升本智能备考系统）

> 适用方案：`gvenzl/oracle-xe:11`（Docker）+ `redis/redis-stack`（Docker）+ Spring Boot jar（systemd）+ Nginx（宿主机）。
> 约定：源码放 `/opt/prep-exam-system`；前端 dist 放 `/var/www/prep-exam-demo/prep-exam-front`；后端 jar 放 `/var/www/prep-exam-demo/prep-exam-server.jar`；后端环境文件 `/etc/prep-exam/backend.env`。
> 打勾顺序就是操作顺序；`<...>` 表示按自己的实际值替换（密码取值见 `deploy/course/.env`）。

## 一、动手前：系统与资源准备

- [ ] 系统为 Ubuntu 22.04 / 24.04（x86_64），当前用户有 `sudo` 权限并能 SSH 登录
- [ ] 记下 Ubuntu 虚拟机 IP（如 `ip a` 查 `ens33`），Windows 能 `ping` 通
- [ ] 虚拟机网络模式选 **NAT 或桥接**；如 IP 会变化，按资料用 `vi /etc/netplan/*.yaml` 配静态 IP，`sudo netplan apply` 生效
- [ ] 资源配置：内存 ≥4GB（Oracle 容器 `mem_limit=2g` + 构建），磁盘 ≥20GB
- [ ] 检查资源：`free -h`、`df -h`；不足按资料扩容（`sudo growpart /dev/sda 3` + `sudo resize2fs /dev/sda3`）
- [ ] 确认时区：`timedatectl`，需要时 `sudo timedatectl set-timezone Asia/Shanghai`
- [ ] 检查端口未被占用：`ss -tulnp | grep -E ':(80|443|1521|6379|8001|8088)\b'` 应无输出
- [ ] 规划端口：对外 80（可选 443）、SSH 22；**仅内网** 1521；8088/6379/8001 不对外
- [ ] 上传/拉取源码到 `/opt/prep-exam-system`，确认有 `backend/`、`frontend/`、`db/`、`deploy/`
- [ ] 本机不需要装 Oracle、Redis、Tomcat（前两者用容器，Tomcat 用 Spring Boot 内置）

## 二、安装软件（Ubuntu 上执行）

- [ ] 更新源：`sudo apt update`
- [ ] 安装 Docker + Compose：`sudo apt install -y docker.io docker-compose-v2`（或用官网 Docker 源）
- [ ] 安装 JDK 21：`sudo apt install -y openjdk-21-jdk`
- [ ] 安装 Nginx：`sudo apt install -y nginx`
- [ ] 安装常用工具：`sudo apt install -y curl git unzip`（已装可跳过）
- [ ] 安装 Node.js 22（要在 Ubuntu 上构建前端时）：
      `curl -fsSL https://deb.nodesource.com/setup_22.x | sudo -E bash - && sudo apt install -y nodejs`
- [ ] 如系统启用了防火墙，先放行 SSH：`sudo ufw allow OpenSSH`（或 `sudo ufw allow 22/tcp`）
- [ ] 校验版本：`java -version`（21.x）、`javac -version`、`node -v`（22.18+ 或 24.12+）、`npm -v`、`nginx -v`
- [ ] 校验 Docker：`sudo docker version`、`sudo docker compose version`
- [ ] 开启开机自启：`sudo systemctl enable --now docker`、`sudo systemctl enable --now nginx`

### Docker 配置（国内镜像加速）

- [ ] 编辑：`sudo vi /etc/docker/daemon.json`，写入课程资料同款 `registry-mirrors`（1panel / rat.dev / daocloud / ustc 等）
- [ ] 生效：`sudo systemctl daemon-reload && sudo systemctl restart docker`

### 可选的用户组便利项

- [ ] `sudo usermod -aG docker $USER`，重新登录后可不带 `sudo` 执行 `docker`（不加也能用 `sudo docker`）

## 三、准备部署目录与配置文件

- [ ] 建目录并授权：
      `sudo mkdir -p /var/www/prep-exam-demo /etc/prep-exam`
      `sudo chmod 755 /var/www/prep-exam-demo`
- [ ] 复制数据库 Compose 环境文件：
      `cd /opt/prep-exam-system`
      `cp deploy/course/.env.example deploy/course/.env && chmod 600 deploy/course/.env`
- [ ] 用 `vim` 修改 `.env`，核对三个密码：
      `ORACLE_SYSTEM_PASSWORD`（Oracle 管理员 system 密码）
      `ORACLE_PASSWORD`（业务用户 prep_exam 密码，字母开头+数字最优，大小写要与 DataGrip 完全一致）
      `REDIS_PASSWORD`（Redis Stack 的 requirepass 密码）
- [ ] 确认磁盘上 `.env` 权限为 600、不要提交到 Git

## 四、启动 Oracle 11g XE 与 Redis Stack 容器

> ⚠️ 如果 `sudo docker ps` 里已经有课程练习留下的同名容器 `oracle11g`（`gvenzl/oracle-xe:11`）在运行，**不要重建/删除它**：
> 只执行 `sudo docker compose -f deploy/course/docker-compose.course.yml --env-file deploy/course/.env up -d redis-stack`，
> 然后直接跳到第五节，用旧容器的 `ORACLE_PASSWORD`（`sudo docker inspect oracle11g --format '{{range .Config.Env}}{{println .}}{{end}}' | grep ORACLE_`）以 `system` 登录建 `prep_exam` 用户即可。

- [ ] 只启动数据库两个服务（无同名容器冲突时）：
      `sudo docker compose -f deploy/course/docker-compose.course.yml --env-file deploy/course/.env up -d oracle11g redis-stack`
- [ ] 如果命令报 `Conflict. The container name "/oracle11g" is already in use`：停止本步，按上方提示复用已有容器，仅 `up -d redis-stack`
- [ ] 看容器在运行：`sudo docker ps`（应看到 `oracle11g`、`redis-stack`，状态 Up）
- [ ] 等 Oracle 就绪：`sudo docker logs -f oracle11g`，直到出现 **`DATABASE IS READY TO USE!`**（首次 1~3 分钟），`Ctrl+C` 退出
      （报错时看 `sudo docker logs oracle11g --tail 100`；`shm_size=1g` 已在 compose 中配好）
- [ ] 验证 Redis：`sudo docker exec -it redis-stack redis-cli -a "$REDIS_PASSWORD" ping` 返回 `PONG`
      （密码不在当前 shell，可直接填 `.env` 里的值）
- [ ] 验证端口监听：`ss -tulnp | grep -E ':(1521|6379|8001)\b'`
      - 1521 为 `0.0.0.0`（供 DataGrip 从 Windows 连；不想开放把 `ORACLE_BIND_IP=127.0.0.1` 或 ufw 限制来源网段）
      - 6379、8001 默认仅 `127.0.0.1`
- [ ] （可选）Redis 控制台：浏览器 `http://服务器IP:8001`（默认仅本机监听；需外部访问把 `.env` 的 `REDIS_BIND_IP` 改 `0.0.0.0` 再 `up -d redis-stack`）

## 五、Oracle 初始化（DataGrip 在 Windows / 或容器内 sqlplus）

- [ ] DataGrip 新建 Oracle 数据源 A：Host=**Ubuntu IP**、Port=**1521**、连接方式选 **SID = `XE`**、User=`system`、Password=`.env` 里的 `ORACLE_SYSTEM_PASSWORD`，`Test Connection` 成功
      （若 Windows 连不上：确认 ufw 放行 1521，如 `sudo ufw allow from 192.168.41.0/24 to any port 1521 proto tcp`）
- [ ] 在 Console 执行建业务用户（三条要点：密码一致、`QUOTA UNLIMITED ON USERS` 必填、只授 `CONNECT,RESOURCE`）：

```sql
CREATE USER prep_exam IDENTIFIED BY "<ORACLE_PASSWORD>"
  DEFAULT TABLESPACE USERS QUOTA UNLIMITED ON USERS
  TEMPORARY TABLESPACE TEMP;
GRANT CONNECT, RESOURCE TO prep_exam;
```

- [ ] 再新建数据源 B：Host=Ubuntu IP、Port=1521、SID=`XE`、User=`prep_exam`、Password=`<ORACLE_PASSWORD>`，连接成功
- [ ] 在数据源 B 的 Console 打开并整体执行 `db/01-prep-exam-system-oracle-init.sql`（15 张表）
- [ ] （可选）再执行 `db/01-prep-exam-system-oracle-init.sql`（2 账号 + 23 科 + 1327 题）；不执行也行，后端首次启动会自动写题库
- [ ] 校验建表：`SELECT COUNT(*) FROM user_tables;` → 12
- [ ] 校验题库（若导入了 data 脚本）：`SELECT COUNT(*) FROM question;` → 64；`SELECT COUNT(*) FROM subject;` → 5
- [ ] 如果是直接在 Ubuntu 容器里用 sqlplus：
      `sudo docker exec -it oracle11g sqlplus system/<ORACLE_SYSTEM_PASSWORD>@XE`
      `sudo docker exec -it oracle11g sqlplus prep_exam/<ORACLE_PASSWORD>@XE`

## 六、构建后端 jar 与前端 dist

- [ ] 构建后端：
      `cd /opt/prep-exam-system/backend/prep_exam_system_backend`
      `bash ./mvnw -B -DskipTests package`
- [ ] 确认产物：`ls -lh target/prep_exam_system_backend-1.0.0.jar`
- [ ] 放到运行目录并授权给 `www-data`：
      `sudo cp target/prep_exam_system_backend-1.0.0.jar /var/www/prep-exam-demo/prep-exam-server.jar`
      `sudo chmod 644 /var/www/prep-exam-demo/prep-exam-server.jar`
      `sudo chown -R www-data:www-data /var/www/prep-exam-demo`
- [ ] 构建前端：
      `cd /opt/prep-exam-system/frontend`
      `npm ci && npm run build`
- [ ] 确认产物：`ls dist/index.html dist/assets/`
- [ ] 复制 dist 到 Nginx 目录并设权限（目录 755、文件 644）：
      `sudo cp -r dist/. /var/www/prep-exam-demo/prep-exam-front/`
      `sudo chown -R www-data:www-data /var/www/prep-exam-demo/prep-exam-front`
      `sudo find /var/www/prep-exam-demo/prep-exam-front -type d -exec chmod 755 {} +`
      `sudo find /var/www/prep-exam-demo/prep-exam-front -type f -exec chmod 644 {} +`

## 七、配置并启动后端（systemd）

- [ ] 写 `/etc/prep-exam/backend.env`（`sudo vi`），内容：

```ini
SERVER_ADDRESS=127.0.0.1
SERVER_PORT=8088
ORACLE_URL=jdbc:oracle:thin:@127.0.0.1:1521:XE
ORACLE_USER=prep_exam
ORACLE_PASSWORD=<与 .env 的 ORACLE_PASSWORD 一致>
REDIS_HOST=127.0.0.1
REDIS_PORT=6379
REDIS_PASSWORD=<与 .env 的 REDIS_PASSWORD 一致>
REDIS_DATABASE=0
```

- [ ] 设权限：`sudo chmod 600 /etc/prep-exam/backend.env && sudo chown root:root /etc/prep-exam/backend.env`
- [ ] 写 `/etc/systemd/system/prep-exam-backend.service`：
      `Description=Prep Exam System Backend (SpringBoot 4 / Oracle 11g XE / Redis Stack)`
      `After=network-online.target docker.service`、`Wants=network-online.target`
      `User=www-data`、`Group=www-data`
      `WorkingDirectory=/var/www/prep-exam-demo`
      `EnvironmentFile=/etc/prep-exam/backend.env`
      `ExecStart=/usr/bin/java -Xms256m -Xmx512m -Duser.timezone=Asia/Shanghai -jar /var/www/prep-exam-demo/prep-exam-server.jar`
      `SuccessExitStatus=143`、`Restart=on-failure`、`RestartSec=5`
      `[Install] WantedBy=multi-user.target`
- [ ] 加载并启动：
      `sudo systemctl daemon-reload`
      `sudo systemctl enable --now prep-exam-backend`
      `sudo systemctl status prep-exam-backend --no-pager`
- [ ] 看日志排错：`sudo journalctl -u prep-exam-backend -n 80 --no-pager`
- [ ] 后端自测（必须先通再配 Nginx）：
      `curl -s http://127.0.0.1:8088/api/meta/subjects | head -c 160` → 返回含 4 个科目的 JSON
- [ ] 如首启日志出现「示例题库初始化完成：4 个科目，64 道题目」说明自动题库写入成功

## 八、配置 Nginx 站点与防火墙

- [ ] 复制站点配置：`sudo cp deploy/course/nginx-site.conf /etc/nginx/sites-available/prep-exam`
- [ ] 启用站点软链接：`sudo ln -sf /etc/nginx/sites-available/prep-exam /etc/nginx/sites-enabled/prep-exam`
- [ ] 停用默认站点（防止抢 80）：`[ -e /etc/nginx/sites-enabled/default ] && sudo mv /etc/nginx/sites-enabled/default /etc/nginx/sites-enabled/default.disabled`
- [ ] 检查语法：`sudo nginx -t` → `syntax is ok` / `test is successful`
- [ ] 平滑重载：`sudo systemctl reload nginx`（或 `sudo nginx -s reload`）
- [ ] 防火墙放行（ufw 为 active 时）：`sudo ufw allow 'Nginx HTTP'`（等价 `sudo ufw allow 80/tcp`）
      - 若用 ufw 且 DataGrip 远程连 Oracle：再单独限制来源放行 1521：`sudo ufw allow from <实验网段> to any port 1521 proto tcp`
      - 确认 8088、6379 不对公网放行
- [ ] 本机验收：`curl -I http://127.0.0.1/` 返回 200；`curl -s http://127.0.0.1/api/meta/subjects | head -c 120` 返回科目 JSON（验证 `/api` 反代通）

## 九、浏览器验收与功能抽查

- [ ] Windows 浏览器打开 `http://<Ubuntu IP>`，能看到登录页且无样式丢失
- [ ] 管理员登录 `admin / 123456` → 系统概览、用户与角色；可新建账号并把角色改为教师/学生
- [ ] 教师登录 `teacher / 123456` → 教学工作台、题库管理（能看到 1327 题）、学生学情（只读）
- [ ] 学生登录 `student / 123456`，检查：学习概览有数据/空态正常 → 智能刷题答一题看解析 → 模拟考试组卷交卷 → 错题本/收藏 → 学情分析图表 → 学习计划
- [ ] 管理员「题库管理」新增题目→编辑→下架/上架→JSON 批量导入；「用户管理」看用户列表
- [ ] 刷新 `/practice`、`/exam` 等前端路由不 404（验证 `try_files` 生效）
- [ ] 重启自启验证：`sudo reboot` 后依次检查 `sudo docker ps`（oracle11g、redis-stack Up）、`systemctl is-active prep-exam-backend nginx` 均为 active，再刷新页面
- [ ] 资源检查：`free -h`、`df -h`、`sudo docker stats --no-stream`

## 十、安全收尾与提交记录

- [ ] 登录系统修改 `admin` 默认密码；在用户管理中禁用或改密演示账号 `student`
- [ ] 确认 `.env` 与 `/etc/prep-exam/backend.env` 权限均为 600，未加入 Git
- [ ] 确认 Oracle 1521 仅实验网可访问，6379/8001/8088 不对外
- [ ] （可选，按资料进阶）HTTPS：自签证书 + 443 + 80→443 跳转 + `ufw allow 443/tcp`
- [ ] （可选）Nginx 限流 `limit_req_zone/limit_conn_zone` + 429；双实例 `upstream` 负载均衡；Ansible 批量部署
- [ ] （可选）备份：Oracle 数据卷 `oracle-data` + 定期 `expdp`/cron；Redis 持久化卷 `redis-data`
- [ ] 记录到实训报告：服务器 IP、访问地址、服务端口、目录路径、systemd 服务名、容器名、验证命令与结果（截图）

---

### 最快命令串（复制前把 `<...>` 和密码换成自己的）

```bash
# 1. 环境
sudo apt update && sudo apt install -y docker.io docker-compose-v2 openjdk-21-jdk nginx curl git unzip
sudo curl -fsSL https://deb.nodesource.com/setup_22.x | sudo -E bash - && sudo apt install -y nodejs
sudo systemctl enable --now docker nginx

# 2. 数据库容器
cd /opt/prep-exam-system
cp deploy/course/.env.example deploy/course/.env && chmod 600 deploy/course/.env
vim deploy/course/.env         # 核对三个密码
sudo docker compose -f deploy/course/docker-compose.course.yml --env-file deploy/course/.env up -d oracle11g redis-stack
sudo docker logs -f oracle11g  # 等 DATABASE IS READY TO USE!；同时按第五节在 DataGrip 建用户+执行 schema

# 3. 构建 + 部署后端/前端
cd /opt/prep-exam-system
(cd backend/prep_exam_system_backend && bash ./mvnw -B -DskipTests package)
sudo mkdir -p /var/www/prep-exam-demo /etc/prep-exam
sudo cp backend/prep_exam_system_backend/target/prep_exam_system_backend-1.0.0.jar /var/www/prep-exam-demo/prep-exam-server.jar
(cd frontend && npm ci && npm run build)
sudo mkdir -p /var/www/prep-exam-demo/prep-exam-front
sudo cp -r frontend/dist/. /var/www/prep-exam-demo/prep-exam-front/
sudo chown -R www-data:www-data /var/www/prep-exam-demo
sudo find /var/www/prep-exam-demo/prep-exam-front -type d -exec chmod 755 {} +
sudo find /var/www/prep-exam-demo/prep-exam-front -type f -exec chmod 644 {} +

# 4. 后端 systemd 与 Nginx（backend.env 和 unit 内容见第七节）
sudo vim /etc/prep-exam/backend.env && sudo chmod 600 /etc/prep-exam/backend.env
sudo vim /etc/systemd/system/prep-exam-backend.service
sudo systemctl daemon-reload && sudo systemctl enable --now prep-exam-backend
curl -s http://127.0.0.1:8088/api/meta/subjects | head -c 160; echo
sudo cp deploy/course/nginx-site.conf /etc/nginx/sites-available/prep-exam
sudo ln -sf /etc/nginx/sites-available/prep-exam /etc/nginx/sites-enabled/prep-exam
[ -e /etc/nginx/sites-enabled/default ] && sudo mv /etc/nginx/sites-enabled/default /etc/nginx/sites-enabled/default.disabled
sudo nginx -t && sudo systemctl reload nginx
sudo ufw allow OpenSSH && sudo ufw allow 'Nginx HTTP'
curl -I http://127.0.0.1/ && curl -s http://127.0.0.1/api/meta/subjects | head -c 120; echo
```
