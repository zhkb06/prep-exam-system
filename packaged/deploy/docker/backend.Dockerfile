# ============================================================================
# 河北专升本智能备考系统 · 后端运行时镜像
# 构建上下文：packaged/（发布包根目录，内含 backend/prep_exam_system_backend-1.0.0.jar）
# 构建命令：
#   cd packaged
#   docker build -f deploy/docker/backend.Dockerfile -t prep-exam-backend:1.0.0 .
# 说明：直接基于已构建好的 jar 打包运行时镜像，VM 上不需要 Maven 与源码依赖，构建快、可离线复现。
#       数据库与 Redis 通过环境变量注入（compose 或 --env-file /etc/prep-exam/backend.env）。
# ============================================================================
FROM eclipse-temurin:21-jre

LABEL org.opencontainers.image.title="prep-exam-backend" \
      org.opencontainers.image.description="河北专升本智能备考系统 后端服务" \
      org.opencontainers.image.version="1.0.0"

ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-Xms256m -Xmx512m -Duser.timezone=Asia/Shanghai"

RUN groupadd --system prep && useradd --system --gid prep --no-create-home --shell /usr/sbin/nologin prep

WORKDIR /app
COPY --chown=prep:prep backend/prep_exam_system_backend-1.0.0.jar /app/app.jar

USER prep
EXPOSE 8088

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
