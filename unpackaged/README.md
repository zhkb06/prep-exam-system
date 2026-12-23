# 未打包版（源码版）

本目录是项目**源码版**，适合在 IDEA / HBuilderX 中继续开发、调试或修改，不包含构建产物和依赖目录。

## 目录

```
unpackaged/
├── backend/
│   └── prep_exam_system_backend/   # Maven 源码工程（pom.xml + src + mvnw）
└── frontend/                       # Vue 3 + Vite + TS 源码（package.json + src + public + 配置）
```

已排除：`target/`、`data*/`、`.idea/`、`node_modules/`、`dist/`、`.vite/`、临时 Vite 配置与日志。

## 本地启动

### 后端（IDEA）

- 打开 `backend/prep_exam_system_backend`，JDK 21。
- 快速验证：`Active profiles = dev`（H2 + 本地缓存，无需 Oracle/Redis）。
- 连接虚拟机 Oracle：新增 `application-vm.yaml` 已存在，运行配置用 `Active profiles = vm`，环境变量 `ORACLE_PASSWORD=123456`。
- 端口 `8088`。

### 前端（HBuilderX 或命令行）

```bash
cd frontend
npm install
npm run dev
```

浏览器访问 `http://localhost:5173`（Vite 代理 `/api` 到 `http://localhost:8088`）。

## 打包

需要生成可部署版本时，在项目根目录执行：

```bash
# 后端
cd backend/prep_exam_system_backend
./mvnw -DskipTests package

# 前端
cd ../../frontend
npm run build
```

产物分别是 `target/prep_exam_system_backend-1.0.0.jar` 与 `frontend/dist/`。

## 数据库脚本

项目根目录 `../db/` 只保留两个 SQL：

- `01-prep-exam-system-oracle-init.sql`：全新库一键脚本（用户 prep_exam / 123456 + 15 表 + 初始数据）
- `02-prep-exam-system-oracle-upgrade.sql`：旧库升级脚本（幂等补公告表和审计表）
