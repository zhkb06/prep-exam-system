# 河北专升本智能备考系统 · prep-exam-system

面向河北专升本考生的「**学生学 · 教师教 · 管理员管**」三端智能备考平台，按 2026 河北专升本考试说明与专业对照表构建，覆盖 10 个报考大类、23 个考试科目、1327 道题库与 69 套全真模拟卷；支持报考大类过滤、考试年份自动判定、3D 知识掌握沙盘、班级作业闭环与 2027 备考资料包。

> 最终版本：**2026-12-23 定稿版**　｜　后端 jar SHA256：`477991f0c4bf1000d417d26509c9df725b2ed24256722624c13e80074308ca03`
> 演示地址（内网虚拟机）：<http://192.168.129.101>

---

## 一、核心功能

| 端 | 菜单 | 核心能力 |
| --- | --- | --- |
| 学生端 | 学习概览、我的作业、智能刷题、模拟考试、错题本、知识点、学情分析、学习计划、收藏夹、备考资料、通知公告 | 注册选报考大类 + 考试年份；只展示本大类科目与资料；智能/章节/随机/错题重练 4 种刷题；套卷模考与自定义组卷；错题按遗忘曲线排程（答错即刻到期，答对 1→2→4→7→15→30 天）；3D 知识掌握沙盘；学习计划新建与打卡；通知中心 |
| 教师端 | 教学工作台、班级管理、作业管理、题库管理、学生学情、备考资料、公告管理 | 3D 题库楼群（点击柱体带科目跳题库）；建班/加学生；按套卷或章节均匀抽题布置作业并统计提交；题库 CRUD 与 JSON 批量导入；只看自己班级学生；公告仅可管理自己发布的 |
| 管理员端 | 系统概览、用户与角色、班级管理、备考资料、公告管理、操作日志 | 新建账号（学生必选大类 + 考试年份）；改角色/启停/重置密码/删除账号（不能删/禁用自己）；管理全部班级与公告；操作审计日志 |

### 业务亮点

- **报考大类过滤**：注册 / 个人设置从 10 个报考大类（经济学类、管理学类、理工类、农学类、教育学类、文学类、法学类、历史学类、医学类、艺术类）中选择，系统只展示本大类考试科目（政治、英语公共课 + 本大类专业考核科目）；后端对跨大类练习/考试/套卷/推荐/学情请求返回 **403**；备考资料按大类筛选（理工类 7 份、艺术类含各术科说明）。
- **考试年份自动判定考试时间**：只填考试年份（2027~2030），系统自动换算考试日期——2023—2026 用省考试院官方日期（4 月 22 / 20 / 19 / 18 日），未公布年份按「4 月第 3 个周六」推算（2027→2027-04-17、2028→2028-04-15、2029→2029-04-21），页面标注判定来源。
- **3D 可视化（three.js）**：学生端「3D 知识掌握沙盘」（每知识点一根立柱，柱高/颜色=掌握度，按科目分区，拖拽旋转、滚轮缩放、透视/俯瞰切换、悬浮详情、点击进入专项练习）；教师端「3D 题库楼群」（柱高=题目数量，点击跳转题库并预填科目）。
- **备考资料包**：4 份 2027/2026 政策文件（站内阅读全文 + 官方原文外链）+ 29 份 2026 官方考试说明 PDF（约 11 MB，Nginx 静态直出）+ 2027 备考时间线。
- **班级与作业闭环**：教学班级、布置作业（套卷/章节抽题）、学生作答自动判分、提交统计。
- **全新 UI/UX**：「清晓·学院蓝」设计系统，浅色侧栏 + 面包屑顶栏，20 个页面统一风格。

---

## 二、技术选型

| 层 | 选型 | 说明 |
| --- | --- | --- |
| 后端 | JDK 21、Spring Boot 4.2.0、MyBatis-Plus 3.5.19、Sa-Token 1.46 | Maven Wrapper 构建；统一响应 `{code,data,message}`；Sa-Token 角色鉴权 + 业务范围校验；`RedisSaTokenDao` 实现 Redis 会话共享 |
| 数据库 | Oracle 11g XE（Docker，SID=XE，schema `prep_exam`） | 21 张表；`db/01` 全新初始化、`db/02` 幂等升级 |
| 缓存 / 会话 | Redis Stack（Docker，仅回环监听） | 科目树缓存、学情报告缓存、排行榜 ZSet、Sa-Token 会话（前缀 `satoken:`） |
| 前端 | Vue 3 + Vite + TypeScript + Pinia + Vue Router + ECharts 6 + three.js 0.187 + lucide | 三端路由与导航；生产产物由 Nginx 托管 |
| 部署 | Ubuntu 22.04 + Nginx + systemd 双实例（8088/8089）+ Docker Compose（可选）+ Ansible | 裸机部署脚本、Ansible 幂等 playbook、一键部署脚本、后端/前端 Docker 运行时镜像 |
| 接口调试 | ApiPost / Postman 集合 | `docs/05-使用与接口/prep-exam-system-ApiPost直接运行版.json` 等 |

---

## 三、目录结构

```text
prep-exam-system/
├── README.md                     # 本文件
├── ansible/                      # Ansible 自动化部署（ansible.cfg / inventory / site.yml / tasks / templates）
├── db/
│   ├── 01-prep-exam-system-oracle-init.sql      # 全新库：21 表 + 全量初始数据
│   └── 02-prep-exam-system-oracle-upgrade.sql   # 旧库幂等升级
├── docs/                         # 全部项目文档（分类归档，索引见 docs/README.md）
│   ├── README.md                 # 文档总索引（分类 / 阅读顺序）
│   ├── 01-总览/                  # 五阶段总览-最终版.md
│   ├── 02-部署与运维/            # 最终部署流程、阶段三/四部署、双节点、运维交接、任务分解
│   ├── 03-验收与提交/            # 阶段五-提交物文档(.md/.docx)、阶段五-验收与上线交割、阶段五提交材料/截图(20 张)
│   ├── 04-实训任务/              # 阶段一~五实训任务-技术版.md + 同名 .docx
│   ├── 05-使用与接口/            # 组员使用文档、接口文档、ApiPost/Postman 集合
│   └── 06-参考资料/              # 2027考纲与政策资料(29 份 PDF)、UIUX方案、题库审计、KingbaseES评估
├── packaged/                     # 发布包（可直接上传服务器部署）
│   ├── ansible/                  # Ansible 文件同步副本
│   ├── backend/prep_exam_system_backend-1.0.0.jar
│   ├── frontend/dist/            # 前端构建产物（index.html + assets + materials/29 PDF）
│   ├── db/                       # SQL 同步副本
│   ├── deploy/                   # systemd / nginx / backup / monitor / docker / 一键部署脚本
│   ├── docs/                     # 文档同步副本
│   ├── 阶段五提交物_2026-12-23.zip
│   └── SHA256SUMS.txt
└── unpackaged/                   # 源码工程
    ├── backend/prep_exam_system_backend/   # Maven 源码（pom.xml + src + mvnw）
    └── frontend/                           # Vue 3 + Vite + TS 源码
```

---

## 四、快速开始

### 4.1 演示账号

| 角色 | 账号 | 密码 | 说明 |
| --- | --- | --- | --- |
| 学生 | `student` | `123456` | 演示档案：计算机科学与技术 → 理工类（7 门科目） |
| 教师 | `teacher` | `123456` | 教学工作台 / 班级 / 作业 / 题库 / 学情 |
| 管理员 | `admin` | `123456` | 用户与角色 / 班级 / 公告 / 操作日志 |

### 4.2 方式一：Ansible 自动化部署（推荐）

```bash
# 上传发布包到 VM（在 Windows 端）
scp -r packaged worker1@192.168.129.101:/opt/prep-exam-system/
scp -r db       worker1@192.168.129.101:/opt/prep-exam-system/

# 在 VM 上执行
cd /opt/prep-exam-system/packaged/ansible
sudo apt-get install -y ansible python3-urllib3      # 仅一次
ansible-playbook -i inventory.ini site.yml --tags verify --ask-become-pass   # 只读验收
ansible-playbook -i inventory.ini site.yml --ask-become-pass                 # 幂等部署
```

playbook 内容：预检 → apt 基础包/账号/目录权限 → 检查并拉起 `oracle11g`/`redis-stack`（不重建）→ 分发 jar、生成 env（已有则保留）、`rsync --delete` 同步 dist → systemd 双实例 → Nginx 集群配置 → 备份/巡检脚本与 cron → 健康验收。详见 `ansible/README.md`。多主机（双节点）示例见 `ansible/inventory.ini` 注释与 `docs/02-部署与运维/双节点扩容方案.md`。

### 4.3 方式二：一键部署脚本（裸机 systemd 双实例）

```bash
cd /opt/prep-exam-system/packaged
sudo ./deploy/deploy-baremetal.sh --skip-build    # 用现成 jar + dist 一键部署并自动验收
```

脚本自动识别发布包目录/源码目录，双实例 8088+8089 + 集群 Nginx，不覆盖已有 env，`rsync --delete` 同步前端，部署后轮询健康并验收两实例 UP、首页/资料/大类接口 200。首次从零部署请先看 `deploy/README.md`。

### 4.4 方式三：Docker 镜像与 Compose（容器化交付）

```bash
cd /opt/prep-exam-system/packaged
sudo docker build -f deploy/docker/backend.Dockerfile  -t prep-exam-backend:1.0.0  .
sudo docker build -f deploy/docker/frontend.Dockerfile -t prep-exam-frontend:1.0.0 .
# 全栈 Compose（独立干净 Docker 宿主机使用，勿与 systemd 版同机同端口运行）
./deploy/deploy-docker.sh
```

镜像基于 `eclipse-temurin:21-jre` 与 `nginx:stable-alpine`，直接打包现成 jar/dist；Compose 编排（Oracle 11g XE + Redis Stack + 后端 + 前端）见 `deploy/course/docker-compose.course.yml`。详见 `deploy/docker/README.md`。

### 4.5 方式四：本地源码开发（IDE + Vite）

后端（JDK 21）：

```bash
cd unpackaged/backend/prep_exam_system_backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev    # H2 + 内存会话，无需 Oracle/Redis
```

前端：

```bash
cd unpackaged/frontend
npm install
npm run dev        # http://localhost:5173，已代理 /api 到 8088
```

- `dev` profile：H2 内存库 + 本地缓存（本地快速看效果）
- `vm` profile：连接虚拟机 Oracle/Redis（见 `docs/02-部署与运维/最终部署流程.md`）
- 生产：不指定 profile，通过 `/etc/prep-exam/backend.env` 环境变量提供数据库与 Redis 配置（见 `docs/02-部署与运维/阶段三-应用部署.md`）

---

## 五、数据与验证基线

| 项 | 数值 |
| --- | --- |
| 科目 / 章节 / 知识点 | 23 / 104 / 200 |
| 题库（单选 / 多选 / 判断 / 填空） | **1327**（575 / 167 / 290 / 295），全局题干去重，来源为「…考试说明·仿真练习」（非真题） |
| 全真模拟套卷 / 卷题关系 | 69 / 837 |
| 专业对照表 | 42 行 → 归并 10 个报考大类 |
| 考试说明 PDF | 29 份官方 2026 考试说明（约 11 MB）+ 4 份政策文件 |
| 数据库表 | 21 张（含 `teaching_class`、`assignment`、`assignment_submission`、`sys_user.class_id`） |

验证记录（2026-12-23 最终版）：

| 层次 | 方法 | 结果 |
| --- | --- | --- |
| 后端单测 | `./mvnw test` | 12 项全部通过 |
| 后端接口（dev/H2） | 注册/登录/改资料/管理员建号/练习/套卷/推荐/学情 | 10 大类、7 科（理工）/4 科（艺术）过滤、跨大类 403、2027→04-17 / 2028→04-15 / 2029→04-21 日期换算全部通过 |
| 前端构建 | `npm run build`（vue-tsc + vite） | 成功，无类型错误 |
| 浏览器端到端 | 无头 Chrome + CDP | 注册（大类+年份+实时科目/日期）→首页（7 科目/倒计时）→刷题下拉 7 项→备考资料 7 份 PDF→个人设置回显→3D 沙盘交互全部通过 |
| Ansible | 只读验收 + 全量幂等部署 | verify `ok=16 changed=0 failed=0`；deploy `ok=45 changed=5 failed=0` |
| Docker 镜像 | 构建 + 容器运行验证 | `prep-exam-backend:1.0.0`（556MB）、`prep-exam-frontend:1.0.0`（123MB）；后端容器 health UP + 大类 10；前端容器首页/资料/PDF 200；compose 配置校验通过 |
| 一键部署 | `deploy-baremetal.sh --skip-build` | 双实例全项 `[OK]`，输出「一键部署完成并验收通过」，耗时 15.2s |
| 双实例 / 高可用 | 阶段四 4.1~4.7 | 跨实例会话 200、停 8088 自动切 8089、整机重启自启、Redis 重启会话不丢、expdp/impdp 恢复计数一致、巡检告警可触发 |
| 上线观察 | T+0 + T+10 分钟压缩观察 | 三服务 active、两实例 UP、首页/资料/大类 200（截图与说明见提交物 8.2） |

> 评分要点对照（13 项）：✅ 10 项、➖ 不适用 1 项（KingbaseES，按技术选型使用 Oracle，不需要人大金仓）、⚠️ 2 项（两节点就绪、双节点负载——双节点需第二台机器，方案已备）。详见 `docs/01-总览/五阶段总览-最终版.md` 第七节。

---

## 六、文档导航

| 分类 | 文档 |
| --- | --- |
| 文档总索引 | `docs/README.md`（全部文档分类说明、阅读顺序与归档约定） |
| 项目总览与验收 | `docs/01-总览/五阶段总览-最终版.md`、`docs/01-总览/河北专升本智能备考系统-需求文档.docx`（需求规格说明书 SRS）、`docs/01-总览/河北专升本智能备考系统-需求文档.docx`（需求规格说明书 SRS）、`docs/03-验收与提交/阶段五-提交物文档.md/.docx`（验收报告与上线交割单，含 20 张证据截图）、`docs/03-验收与提交/阶段五-验收与上线交割.md`（5.1~5.7） |
| 使用与接口 | `docs/05-使用与接口/组员使用文档.md`、`docs/05-使用与接口/接口文档.md`、`docs/05-使用与接口/prep-exam-system-ApiPost直接运行版.json`、`docs/05-使用与接口/prep-exam-system.postman_collection.json` |
| 部署与运维 | `docs/02-部署与运维/最终部署流程.md`、`docs/02-部署与运维/阶段三-应用部署.md`、`docs/02-部署与运维/阶段四-双实例负载均衡部署.md`（4.1~4.8）、`docs/02-部署与运维/运维命令速查与交接表.md`、`docs/02-部署与运维/双节点扩容方案.md`、`ansible/README.md`、`packaged/deploy/README.md`、`packaged/deploy/docker/README.md` |
| 实训任务（技术版） | `docs/04-实训任务/阶段一实训任务-技术版.md` … `docs/04-实训任务/阶段五实训任务-技术版.md`，同名 `.docx` 见 `docs/04-实训任务/阶段一实训任务.docx` … `docs/04-实训任务/阶段五实训任务.docx` |
| 质量与设计 | `docs/06-参考资料/题库质量审计报告-2027.md`、`docs/06-参考资料/UIUX与业务重构方案.md`、`docs/06-参考资料/KingbaseES适配评估.md` |
| 2027 备考资料 | `docs/06-参考资料/2027考纲与政策资料/`（含 29 份 PDF）；系统内 `/materials` 页面可在线阅读与下载 |

---

## 七、已知限制与后续

1. 正式对外使用前：修改三端演示口令并同步更新 env 与交接表；建议配置 HTTPS 证书。
2. 登录失败限流/验证码未实现（内网实验环境可接受）；Oracle 11g XE 为单点，依赖 expdp 每日备份与恢复演练。
3. 当前仅 1 台 Ubuntu 节点（单机双实例 8088+8089）；接入第二台节点后的完整步骤与 3 上游 Nginx 模板见 `docs/02-部署与运维/双节点扩容方案.md`。
4. 2027 年考试说明、报考公告、专业对照表发布后：更新 `docs/06-参考资料/2027考纲与政策资料/` 与 `frontend/public/materials/index.json`；如专业对照表调整，同步更新 `exam_major` 表并重启后端（大类缓存 10 分钟自动失效）。
5. 数据库按技术选型使用 Oracle 11g XE，不需要人大金仓（KingbaseES）；若需迁移的评估清单见 `docs/06-参考资料/KingbaseES适配评估.md`（备查）。

---

## 八、说明

- 题库题目为按 2026 考试说明与考纲组织的**仿真练习**，来源统一标注「…考试说明·仿真练习」，非官方真题；
- 2027 年考试说明/报考公告截至 2026-12-23 尚未发布，系统内政策依据为 2027 招生工作通知（冀教学〔2026〕9 号）+ 2026 版考试说明基准；
- 本项目为课程实训/毕业设计用途，按教学与演示场景组织，正式上线前请完成第 七 节的安全与配置调整。
