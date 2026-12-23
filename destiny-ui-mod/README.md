# Destiny UI

《东方道术 × 西方魔法 × 匠魂》整合包的命石独立界面附属 mod（Minecraft 1.20.1 / Forge）。

- 右键 `kubejs:destiny_stone`：未定命打开选系界面，已定命打开命格状态界面。
- 可改按键（默认不绑定）随时打开命格状态界面。
- 命格数值逻辑仍由整合包 KubeJS 脚本负责；确认定命时由服务端执行既有 `destiny choose <school>` 指令。
- 命格数据读取 KubeJS 写入玩家实体 NBT 的 `KubeJSPersistentData`（与 Forge `getPersistentData()` 不是同一份顶层数据），再通过自定义网络包同步到客户端。

构建（JDK 17）：

```sh
JAVA_HOME=~/workspace/.jdk/jdk-17.0.20.1+1 ./gradlew build
```

产物在 `build/libs/destinyui-1.0.0.jar`。

若 ForgeGradle 在线下载被代理证书拦截（PKIX 校验失败），用离线构建脚本（依赖本机已有的命名版客户端 jar 与映射表）：

```sh
./build-manual.sh
```
