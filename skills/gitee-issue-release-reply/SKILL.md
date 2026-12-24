---
name: gitee-issue-release-reply
description: 版本（正式版 / SNAPSHOT 快照版）发布后，用 gitee CLI 批量回复并关闭 Gitee issue 的工作流：确定 issue 范围、核实版本已发布、按模板撰写修复说明与配置方法、发布评论并验证编码、关闭 issue。当任务涉及「回 issue / 关 issue / 发版了通知 issue / 快照版已发布回个消息」且目标仓库托管在 Gitee 时使用。
---

# Gitee Issue 发布回复与关闭

## Overview

版本发布后，把「哪个 issue 被这次版本修复 / 新增了什么配置 / 怎么用新版」逐一回复到对应 issue 并关闭。核心工具是已登录的 `gitee` CLI（Node 实现），配合 Maven 仓库 metadata 核实发布状态。本 skill 与具体项目解耦：`<owner>/<repo>`、模块坐标、仓库地址按当前项目替换。

## 前置条件

- `gitee` CLI 已安装并完成 `gitee auth` 登录。
- 明确目标仓库 `<owner>/<repo>`。**始终显式传 `-R <owner>/<repo>`**：本地 git remote 可能配置了多个 push URL（如 GitHub + Gitee + GitCode），CLI 默认推断会取到第一个，导致操作错仓库。

## 工作流

### 1. 确定 issue 范围

- 从 `CHANGELOG.md` 未发布段 / 本次发版说明中提取 issue 编号（形如 `#IL48CU`）与对应提交。
- `gitee issue list -R <owner>/<repo> -s open -l 100 --json=number,title,state,body,labels` 列出全部 open issue，与提取的编号对齐。
- 逐个核对是否**真的被本次版本修复**：
  - `gitee issue view <number> -R <owner>/<repo>` 看正文；
  - `curl -sS "https://gitee.com/api/v5/repos/<owner>/<repo>/issues/<number>/comments?per_page=100"` 读全部评论（维护者历史回复里常有技术上下文）；
  - 对照 git log / CHANGELOG 中的提交确认修复真实存在。
- 把 issue 分三类：
  1. **已修复** → 回复 + 关闭；
  2. **等用户提供信息**（样本、复现步骤）→ 不动，在最终汇报中说明；
  3. **置顶说明 / 公告类** → 永不动。

### 2. 核实版本已发布（回复前必须做）

- 快照版：`curl -sS "https://central.sonatype.com/repository/maven-snapshots/<groupId 路径>/<artifactId>/<version>-SNAPSHOT/maven-metadata.xml"`，
  确认 `<version>-SNAPSHOT` 在列表中，记录 `<timestamp>` / `<buildNumber>`，**并核对快照时间戳晚于对应修复提交时间**（否则快照里没有该修复，不能这么回复）。
- 正式版：`curl -sS "https://repo1.maven.org/maven2/<groupId 路径>/<artifactId>/<version>/"` 确认目录存在。
- groupId 多段时路径以实际发布的 pom 为准，不要照 README 徽章 URL 猜。

### 3. 撰写评论

按 `references/comment-template.md` 的模板撰写。结构：

1. **issue 对应的修复内容**（具体到行为、⚠️ 行为变更、新增配置项及 Java / yml 两套配置示例、简短代码示例）——每个 issue 单独写，不要复制粘贴同一段；
2. **版本使用说明**（快照版仓库 XML + 版本号 + `mvn clean install -U`；正式版则直接改版本号）；
3. 需要时 `@<反馈者 login>` 提及。

要点：

- 技术细节必须与代码 / CHANGELOG 实际内容一致（字段名、默认值、yml key、访问器名——如 Lombok `@Accessors(fluent = true)` 下是 `pageIndex()` 而非 `getPageIndex()`），写之前 grep 源码核对，不要凭记忆。
- 针对反馈者贴出的具体数据给出可验证的结论（如「你反馈的 `[0.069, ...]` 现在 `1-0.069=0.931 ≥ 0.91` 能判出 270°」）。

### 4. 发布评论并验证

- 评论正文写入**临时目录文件**（`$TEMP` / `mktemp`，不要放仓库目录），UTF-8 编码：

```bash
gitee issue comment <number> -R <owner>/<repo> -b "$(cat "$TEMP/comment_<number>.md")"
```

- 发布后**回读验证编码与内容**（中文乱码必须发现并重发）：

```bash
curl -sS "https://gitee.com/api/v5/repos/<owner>/<repo>/issues/<number>/comments" \
  | node -e "let s='';process.stdin.on('data',d=>s+=d).on('end',()=>{const c=JSON.parse(s);const last=c[c.length-1];console.log(last.user.login,last.created_at);console.log(last.body.slice(0,200))})"
```

- ⚠️ Windows Git Bash 环境注意：`python -c` 处理管道 JSON 会以 `0xC0000142` 静默崩溃，验证一律用上面的 `node -e` + stdin 方式（本仓库维护环境为 Windows + Git Bash）。

### 5. 关闭 issue

```bash
gitee issue close <number> -R <owner>/<repo>
```

逐个执行，输出 `Closed issue #xxx` 即成功。用 `gitee issue list -R <owner>/<repo> -s open` 复核剩余 open 列表符合第 1 步的分类。

### 6. 收尾

- 删除临时评论文件。
- 按 agent 自身的记忆机制记录处理结果（哪些 issue 已回复关闭、哪些保持 open 及原因）。
- 向用户汇报：issue 编号 → 评论要点 → 关闭状态，以及保持 open 的 issue 与原因。

## 安全边界

- 评论是**公开外发**操作：以仓库维护者身份发布。用户明确要求回复时可直接执行；若评论内容涉及对外承诺（如「下个版本支持」）或用户只说「处理一下 issue」而未明说回复+关闭，先给出拟发布的评论文本征求确认。
- **不关闭**第 1 步分类中的第 2、3 类 issue；只关核实过确已修复的。
- 永远不要在评论里贴密钥、内网地址。

## 其他 agent 的接入方式

- Claude Code：把本目录软链或复制到 `.claude/skills/gitee-issue-release-reply/`。
- WorkBuddy：项目级 skill 放 `.workbuddy/skills/gitee-issue-release-reply/`。
- 两者都遵循相同的 `SKILL.md`（Agent Skills 开放格式），本文件即唯一事实源；AGENTS.md 中的引用保证任何读取仓库约定的 agent 都能发现它。
