# 脚本说明

## README 自动更新脚本（爱发电）

`update_afdian_sponsors.py` 从爱发电开放接口读取支持者和订单数据，并更新项目根目录 `README.md` 中的 `afdian-sponsors` 标记区块。

### GitHub 配置

在仓库的 `Settings → Secrets and variables → Actions` 中创建 Repository secret：

| 名称 | 内容 |
| --- | --- |
| `AFDIAN_TOKEN` | 爱发电开放接口 token |

爱发电 user ID 已作为公开标识写入工作流。token 只通过 Secret 注入，禁止提交到仓库。

工作流每天北京时间 10:17 自动运行，也可在 Actions 页面手动执行 `Update Afdian sponsors`。

本地验证命令：

```powershell
$env:AFDIAN_TOKEN = "从本地安全位置读取"
python .github/scripts/update_afdian_sponsors.py
Remove-Item Env:AFDIAN_TOKEN
```

## AtomGit Release 同步脚本

`sync-atomgit-release.js` 把 GitHub Release 的标题、说明、预发布标记和附件同步到 AtomGit。发布前通过只读 Git 查询核对两端标签的实际提交。GitCode 镜像仓禁止 Git 推送；镜像尚未收到标签时，任务明确输出 `sync_status=pending`，不创建 Release，也不声称同步成功。每小时的补偿任务会在镜像就绪后同步最新正式版。已有标签指向不同提交时停止，不覆盖标签，也不回退到默认分支创建错误版本。重复运行会核验标签、更新说明，并按名称跳过已有附件。

### GitHub 配置

在仓库的 `Settings → Secrets and variables → Actions` 中创建 Repository secret：

| 名称 | 内容 |
| --- | --- |
| `GITCODERELEASE` | AtomGit 访问令牌（需仓库读写与 Release 读写权限） |

可选 Repository variables：`ATOMGIT_REPO_OWNER`／`ATOMGIT_REPO_NAME`（默认 `Monica-Pass`／`Monica`）、`ATOMGIT_API_BASE`（默认 `https://api.atomgit.com`）、`ATOMGIT_HOSTS_HACK=true`（写入实测较快的解析地址，默认关闭）。

Git 端点默认使用 API 域名去掉 `api.` 后的同名仓库；需要独立 Git 域名时设置 `ATOMGIT_GIT_URL`，值为对应公开仓库不含凭据的 HTTPS URL。Git 查询不传递 API 令牌，也不修改仓库配置。创建 Release 始终使用核验过的标签提交，不使用可能已变化的 `target_commitish` 分支名。

### 触发方式

工作流 `Sync Releases to AtomGit`：

- 发布新 Release 时自动同步（`release: published`，含草稿转正式发布）。
- 每小时第 17 分钟检查最新正式版并补偿镜像延迟；GitHub 的定时触发可能延后。运行已完成不等于等待中的 Release 已同步，以步骤摘要的 pending/complete 为准。定时任务不批量回填旧版本。
- Actions 页面手动 `Run workflow`，必填 `release_tag`（例如 `V1.0.318`）：同步指定版本；历史 Release 与出错重跑都按 tag 逐个触发，与 Telegram 推送的手动方式一致。

历史体量（2026-10-10 实测）：86 个已发布 Release、132 个附件、共 3.82 GiB，按需逐个回填。

### 本地验证命令

```bash
GITHUB_TOKEN="$(gh auth token)" DRY_RUN=1 node .github/scripts/sync-atomgit-release.js --tag V1.0.318
```

本地要真实写入时去掉 `DRY_RUN=1` 并提供 `ATOMGIT_TOKEN`；不带 AtomGit 令牌的 dry-run 会跳过 AtomGit 查询并在输出里注明。

若持续等待，检查 GitCode 的仓库镜像更新状态；脚本只记录状态、最后成功时间及失败次数，不输出可能包含凭据的镜像配置 URL。镜像停用或上游拉取失败需要在 GitCode 修复；重试不改变镜像设置。

上传结束后回读核对标题、正文、发布状态和附件名称，确认齐全才输出 `sync_status=complete`。回读失败保留已完成内容供下一次幂等重试；此检查不等于对镜像附件下载字节做哈希校验。

同步回归测试（使用本地临时 Git 仓库和模拟 API，不上传文件）：

```bash
node --test .github/scripts/sync-atomgit-*.test.js
```

## README 动态徽章

`update_dynamic_badges.py` 直接读取 GitHub API，将 Stars、Issues、Release 和 Downloads 生成到 `image/badges/`。README 使用仓库内图片，不在读者打开页面时请求第三方动态徽章服务。Stars／Issues 保留 30px，Release／Downloads 保留 24px；Issues 沿用 GitHub 仓库的 `open_issues_count` 口径，包含未关闭的拉取请求。

`Update README badges` 每天北京时间 11:47、发布 Release 时或手动触发时更新。数字以最近一次成功任务为准，定时任务可能延迟。所有 API 读取和 SVG 生成成功后才写文件；API 超时、限流或数量无效会令任务失败，不提交替代图片，README 继续显示上一份已提交的 SVG。

运行 `python -m unittest discover -s .github/scripts -p test_update_dynamic_badges.py` 验证正常生成、分页和失败时保留旧图片。工作流使用自带的 `GITHUB_TOKEN`，无须额外配置第三方服务。
