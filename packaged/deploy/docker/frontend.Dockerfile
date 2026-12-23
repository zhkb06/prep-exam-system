# ============================================================================
# 河北专升本智能备考系统 · 前端运行时镜像
# 构建上下文：packaged/（发布包根目录，内含 frontend/dist：index.html + assets + materials）
# 构建命令：
#   cd packaged
#   docker build -f deploy/docker/frontend.Dockerfile -t prep-exam-frontend:1.0.0 .
# 说明：容器内 Nginx 托管静态站点并把 /api/ 反向代理到 compose 网络中的 backend:8088
#       （配置见 deploy/nginx/default.conf，含 SPA 回退、静态资源缓存、materials 静态直出）。
# ============================================================================
FROM nginx:stable-alpine

LABEL org.opencontainers.image.title="prep-exam-frontend" \
      org.opencontainers.image.description="河北专升本智能备考系统 前端站点（Nginx）" \
      org.opencontainers.image.version="1.0.0"

ENV TZ=Asia/Shanghai

COPY deploy/nginx/default.conf /etc/nginx/conf.d/default.conf
COPY frontend/dist/ /usr/share/nginx/html/

EXPOSE 80
