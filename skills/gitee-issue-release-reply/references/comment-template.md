# 评论模板

## 一、issue 专属段（每条单独撰写）

```markdown
本问题已在 `<version>` 修复（或：本 issue 的 xxx 能力已在 `<version>` 实现）：

- <修复点 1：具体行为，含 ⚠️ 行为变更说明（如有）>
- <修复点 2：新增配置项 / 字段 / 访问器名，必须与源码一致>

<如有新配置，给出两套示例：>

Java：`XxxConfig.builder().xxx(...)`

yml（Spring Boot / Solon 一致）：
```yaml
<config-prefix>:
  xxx: <value>   # 注释说明默认值与生效条件
```

<可选：针对反馈者贴出的数据给出可验证结论，或简短使用代码示例>
```

## 二、版本使用说明段（统一）

### 快照版

```markdown
---

`<version>-SNAPSHOT` 快照版已发布到 Central Portal Snapshots（当前快照构建 `<version>-<yyyymmdd>.<hhmmss>-<buildNumber>`），已包含本修复，欢迎升级验证。

快照版使用方法：
1. 在项目 `pom.xml` 中添加快照仓库：
```xml
<repositories>
  <repository>
    <name>Central Portal Snapshots</name>
    <id>central-portal-snapshots</id>
    <url>https://central.sonatype.com/repository/maven-snapshots/</url>
    <releases>
      <enabled>false</enabled>
    </releases>
    <snapshots>
      <enabled>true</enabled>
    </snapshots>
  </repository>
</repositories>
```
2. 将 `<groupId>:<artifactId>` 的版本改为 `<version>-SNAPSHOT`，执行 `mvn clean install -U` 强制刷新快照。
```

### 正式版

```markdown
---

`<version>` 正式版已发布到 Maven 中央仓库，把 `<groupId>:<artifactId>` 版本升级为 `<version>` 即可验证。
```

## 三、示例（mica-ppocr 2026-12-24 实际发出的 IL581N 评论节选）

```markdown
本 issue 的多卡 GPU 设备指定能力已在 `1.2.8-SNAPSHOT` 实现：

- `PPOcrV6Config` 新增 `cudaDeviceId`（0-based，默认 `0`，对应 ORT `SessionOptions.addCUDA(int)`）；
  Java 侧可通过 `PPOcrV6Config.builder().preferAccelerator(true).cudaDeviceId(2)` 指定，负数按 `0` 处理。
- Spring Boot Starter / Solon Plugin 新增 yml 配置，两端一致：
```yaml
mica:
  ai:
    ppocr:
      prefer-accelerator: true
      cuda-device-id: 2        # 0-based，默认 0，不指定保持默认
```
- 前提：依赖换用 `onnxruntime_gpu` 并安装匹配的 CUDA / cuDNN。
```

## 四、写作红线

- 字段名 / 默认值 / yml key / 访问器名**写前必须 grep 源码核对**（Lombok `@Accessors(fluent = true)` 下访问器是 `pageIndex()` 不是 `getPageIndex()`）。
- 行为变更必须显式标 ⚠️，旧语义配置过的项目要提示重新评估取值。
- 不确定是否修复、或修复未包含在该版本中时，不要回复「已修复」，改回复进度说明且不关闭。
