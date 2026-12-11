# eSIM 保号助手 (eSIM KeepAlive)

一款轻量级 Android 应用，通过从 GitHub 仓库下载预设大小的二进制文件（`payloads/*.bin`），仅消耗可控的几 KB ~ 几 MB 蜂窝数据流量，帮助维持海外 eSIM / 实体 SIM 卡活跃状态。

## 核心功能

- **多档位预设流量**：内置 `10 KB`、`50 KB`、`100 KB`、`256 KB`、`512 KB`、`1 MB (1024 KB)` 档位，并支持 `1 ~ 10240 KB` 自定义流量（基于 HTTP Range 分片）。
- **强制蜂窝移动数据**：开启「强制使用蜂窝移动数据」后，即使手机连接着 Wi-Fi，也会通过 Android `ConnectivityManager` 绑定 `TRANSPORT_CELLULAR` 网卡发起请求，确保流量真实走 eSIM。
- **应用级流量统计**：基于 Android `TrafficStats.getUidRxBytes` / `getUidTxBytes` 实时统计：
  - 本次启动会话消耗流量（含实际下行/上行与文件大小）
  - 历史总用流量与成功保号次数（持久化存储）
  - 最近 30 次保号历史记录
- **可配置 GitHub 仓库**：支持自定义仓库 `owner/repo`、分支及 Raw 基础 URL（可用于配置加速镜像）。

## GitHub Actions 自动构建与发布

- **CI 构建与测试**：`.github/workflows/build.yml` 在每次 `push` / `pull_request` 时自动运行单元测试并构建 Debug APK。
- **自动发布 Release**：`.github/workflows/release.yml` 在推送 `v*` 标签（例如 `git tag v1.0.0 && git push origin v1.0.0`）或手动触发 `workflow_dispatch` 时，自动构建并发布 `esim-keepalive-vX.Y.Z-release.apk` 到 GitHub Releases。
  - 若需使用正式签名证书，可在仓库 Secrets 中配置：`KEYSTORE_BASE64`、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD`；未配置时将自动回退为调试签名以便直接安装测试。

## 使用说明

1. 将本项目推送到你的 GitHub 仓库。
2. 在 App 右上角「设置」中将仓库修改为你的 `用户名/仓库名`（确保仓库为 Public，以便直接访问 `raw.githubusercontent.com`）。
3. 确保手机已开启 eSIM 移动数据，选择所需 KB 档位后点击「立即执行保号」。
