# LuoGameBalance

## 2.0.1 生存重制

默认启用 modern 规则，依赖 SpigotMaster 0.4.10。完整规则、公式、界面与验证说明见 [新版再平衡设计](docs/REBALANCE-2.0.md)。通过 `.\build.ps1` 构建，产物为 `target/luo-game-balance-2.0.1.jar`。Spigot API 和 Master 均为 provided，不打入插件 JAR。

右键铁砧可修理、合并、改名，或使用附魔工坊提取和拆分。附魔等级完整保留，诅咒留在装备上。铁砧加工基础费用减半，历史附加费最多 2 级，总费用最多 15 级。锻造台必须放入对应模板，模板可以反复使用。死亡默认保留 80% 经验。

管理员使用 `/lgb mode legacy` 恢复 1.x 规则（含单材料阶梯升级），使用 `/lgb mode modern` 切回新版。用 `/lgb status` 查看状态，`/lgb reload` 重载配置。普通玩家无需额外权限。

## 许可证

现行 LuoGameBalance 插件的自研源码、资源和测试（`src/`），以及项目构建配置（`pom.xml`）和本说明，采用 `MIT OR Apache-2.0`。使用者可选择 [MIT](LICENSE) 或 [Apache License 2.0](LICENSE-APACHE) 的条款。

[`Legacy/`](Legacy/CONSISTENCY_REPORT.md) 是从历史 JAR 重建的源码和资源归档，保留原有许可与署名。新增的 Apache 2.0 授权仅适用于上述现行项目内容。第三方依赖继续适用各自的许可证与署名。

## 1.0.1 兼容性说明

插件入口现位于 `top.luotiany1`。此版本修复高等级经验计算的整数溢出。升级时只保留一个版本的插件，并保留原有配置。
