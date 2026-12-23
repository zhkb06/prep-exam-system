# Ansible 自动化部署（河北专升本智能备考系统）

用 Ansible 把「阶段一~阶段四」的手工部署固化为可重复执行的 playbook：基础环境 → 容器检查 → 分发 jar/dist → 生成 env（已有则保留）→ systemd 双实例 → Nginx 集群 → 备份/巡检/轮转/cron → 健康验收。

## 目录

```text
ansible/
├── ansible.cfg              # 主机清单、sudo 提权（become_ask_pass=true，执行时会提示输入 sudo 密码）
├── inventory.ini            # 默认本机 local 连接（在 VM 上执行）；含双节点扩容示例注释
├── site.yml                 # 主 playbook（按 tag 可分段执行）
├── group_vars/all.yml       # 路径、端口与（新环境才用到的）凭据模板
├── templates/               # backend.env / backend-2.env / backup.env 的 Jinja2 模板
└── tasks/
    ├── preflight.yml        # 发布包完整性校验、探测已有 env
    ├── base.yml             # apt 包、Docker、prepexam 账号、目录与权限
    ├── containers.yml       # 检查并拉起 oracle11g / redis-stack，等待端口就绪
    ├── app.yml              # 分发 jar、生成 env（不存在时）、rsync dist（--delete）
    ├── systemd.yml          # 安装/启用 prep-exam-backend 与 prep-exam-backend-2
    ├── nginx.yml            # 安装 prep-exam.cluster.conf、nginx -t、启动 Nginx
    ├── ops.yml              # 备份脚本、巡检脚本、logrotate、cron（02:00 备份 / 每 5 分钟巡检）
    └── verify.yml           # 只读验收：健康检查、首页、materials、/meta/categories、jar SHA256
```

## 使用步骤（在 VM 上执行）

前置：VM 上已有发布包 `/opt/prep-exam-system/packaged`（含 jar、dist、deploy 模板）与 `/etc/prep-exam/*.env`；Ansible 控制节点就是这台 VM（`inventory.ini` 默认 `ansible_connection=local`）。

```bash
# 1) 安装 Ansible（只需一次）
sudo apt-get update && sudo apt-get install -y ansible

# 2) 进入发布包中的 ansible 目录
cd /opt/prep-exam-system/packaged/ansible

# 3) 检查 playbook 语法（不连接主机、不改任何东西）
ansible-playbook --syntax-check

# 4) 只跑验收（只读，不改任何东西）
ansible-playbook --tags verify

# 5) 演练模式：只预览变化，不实际修改（command 类任务在 check 模式下会被跳过，属正常）
ansible-playbook --check --diff

# 6) 全量幂等部署（文件未变化则不会重启服务；会提示输入 sudo 密码）
ansible-playbook

# 7) 看到最后输出 "Ansible 部署与验收完成" 即成功；也可以单独再跑一次验收
ansible-playbook --tags verify
```

常用参数：

| 参数 | 作用 |
| --- | --- |
| `--tags base,app` | 只执行基础环境 + 应用分发（其余跳过） |
| `--skip-tags base` | 跳过 apt 安装（离线/不想动软件包时） |
| `-e release_root=/path/to/packaged` | 发布包不在默认路径时指定 |
| `--check --diff` | 演练：只显示将要发生的变更 |

## 幂等与安全说明

- **不覆盖已有 env**：`/etc/prep-exam/backend.env`、`backend-2.env`、`backup.env` 已存在时只校验存在、不会改写；
  若在新机器上从零部署，才用 `group_vars/all.yml` 的变量生成（其中凭据已统一设为教学演示口令 `123456`，正式上线前请改为强密码）。
- **不重建数据库**：`containers` 只检查容器是否存在并在未运行时 `docker start`；不创建、不删除数据卷。容器不存在会直接失败并给出提示。
- **只在变化时重启**：jar/systemd 单元变化才触发 `restart prep-exam backend services`；Nginx 配置变化才 `reload nginx`。
- **前端同步**：`rsync -a --delete` 与手工升级一致，会清理旧 hash 资源并保留 `materials/`。
- **Ansible 控制节点**：默认在 VM 本机以 `worker1` 运行，`become` 提权到 root（执行时输入 sudo 密码）。

## 双节点扩容

`inventory.ini` 末尾给出了 `node1 / node2` 的示例注释。真正双节点时：两台机器都加入 `prep_exam` 组，
Nginx 与 Redis 的部署调整见 `docs/02-部署与运维/双节点扩容方案.md`（当前环境为单机双实例 8088 + 8089）。
