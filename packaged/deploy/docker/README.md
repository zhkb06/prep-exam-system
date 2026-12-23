# Docker 镜像构建与验证（后端 / 前端）

当前发布包采用「**预构建产物 + 运行时镜像**」方案（与线上 jar + systemd 产物完全一致）：

| 镜像 | 基础镜像 | 内容 | 端口 |
| --- | --- | --- | --- |
| `prep-exam-backend:1.0.0` | `eclipse-temurin:21-jre` | `backend/prep_exam_system_backend-1.0.0.jar` → `/app/app.jar`，非 root 用户 `prep` 运行 | 8088 |
| `prep-exam-frontend:1.0.0` | `nginx:stable-alpine` | `frontend/dist/` → `/usr/share/nginx/html`，Nginx 配置用 `deploy/nginx/default.conf`（静态站点 + `/api/` 反代 `backend:8088`） | 80 |

> 构建上下文是 `packaged/`（发布包根目录），不需要在 VM 上安装 Maven / Node，也不必上传源码。

## 1. 构建镜像（在 VM 上执行）

```bash
cd /opt/prep-exam-system/packaged
sudo docker build -f deploy/docker/backend.Dockerfile  -t prep-exam-backend:1.0.0  .
sudo docker build -f deploy/docker/frontend.Dockerfile -t prep-exam-frontend:1.0.0 .
sudo docker images | grep prep-exam
```

## 2. 运行验证（不占用线上端口、不影响 systemd 服务）

后端容器用 `--network host` 共享宿主机网络，直接连本机 Oracle（127.0.0.1:1521）与 Redis（127.0.0.1:6379），
环境变量沿用现有 `/etc/prep-exam/backend.env`，只把端口改为 18099 以避开线上 8088：

```bash
sudo docker run -d --name prep-backend-img-test --network host \
  --env-file /etc/prep-exam/backend.env \
  -e SERVER_ADDRESS=127.0.0.1 -e SERVER_PORT=18099 \
  prep-exam-backend:1.0.0
sleep 15
curl -s http://127.0.0.1:18099/actuator/health; echo
curl -s http://127.0.0.1:18099/api/meta/categories | head -c 120; echo
sudo docker rm -f prep-backend-img-test
```

前端容器映射到 18080 验证静态站点与 materials：

```bash
sudo docker run -d --name prep-frontend-img-test -p 18080:80 prep-exam-frontend:1.0.0
sleep 2
curl -s -o /dev/null -w "镜像前端首页 %{http_code}\n" http://127.0.0.1:18080/
curl -s -o /dev/null -w "镜像备考资料 %{http_code}\n" http://127.0.0.1:18080/materials/index.json
sudo docker rm -f prep-frontend-img-test
```

> 前端容器内的 `/api/` 反代目标是 compose 服务名 `backend:8088`，单容器独立运行时静态页面与 `materials/` 正常，
> 接口反代需配合 `deploy/course/docker-compose.course.yml` 的 `prep-course-net` 网络使用。

## 3. Compose 配置校验

```bash
cd /opt/prep-exam-system/packaged
docker compose -f deploy/course/docker-compose.course.yml config -q && echo "compose 配置校验通过"
```

完整容器化编排（Oracle 11g XE + Redis Stack + 后端 + 前端）见 `deploy/course/README.md`；
注意它使用独立的 `prep-oracle-data` / `prep-redis-data` 数据卷，**不要与线上 `oracle11g` / `redis-stack` 容器同时启动**。
