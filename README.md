# 灵山数字人导览系统 Ollama 版

Java 17、Spring Boot、MyBatis、MySQL、Redis、Ollama、Qwen3、RAG 和工具调用。Java 通过 Ollama 的 OpenAI 兼容接口调用本机模型，并在本地执行景区知识检索和路线推荐。

## 本机启动

启动 Ollama，拉取模型 ollama pull qwen3:4b。然后准备 MySQL 数据库 guide，给专用用户 guide 授权，并启动 Redis 或 Memurai。用环境变量 DB_URL、DB_USER、DB_PASSWORD、REDIS_HOST、REDIS_PORT 指定连接。默认连接本机 MySQL 3306 和 Redis 6379。

在项目目录运行：

    powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\start-local.ps1

## Docker Compose

也可用 start.bat 启动应用、MySQL 和 Redis。此模式要求 Docker Desktop 以及容器能访问宿主机的 Ollama 11435 端口。Compose 默认使用 host.docker.internal。若默认绑定仅允许本机访问而容器连接失败，可先使用本机启动方式。

## 验收

游客端 http://127.0.0.1:8000/visitor ，管理端 http://127.0.0.1:8000/admin 。管理端沿用本地演示登录 admin / 123456。

用 /api/chat 分别验证景点问答和亲子路线。engine 为 java-tool-agent 表示调用了模型，toolTrace 出现 search_knowledge 或 recommend_routes 表示实际执行了工具。模型出错时会走本地回退。tools/verify.ps1 检查形象配置、知识上传、问答、Redis 会话、路线和反馈。

qwen3:4b 为默认模型。如果显存紧张，可拉取 qwen3:1.7b，再给本机启动脚本传 -Model qwen3:1.7b。Compose 模式可通过 .env 设置 AGENT_MODEL。AGENT_TIMEOUT_SECONDS 默认 90 秒。

## 这台电脑上的演示启动

本机已有 MySQL 和 Memurai 程序时，双击 start-demo.bat。脚本使用项目内独立的 .local-runtime 数据目录和端口 13306、16379，原有数据库实例无需改动。该演示实例的 MySQL 使用仅限本机的无密码 root，适用于当前个人电脑上的演示。停止时会关闭脚本启动的数据库进程。

问答需要连接 Redis。使用 start-demo.bat -WithoutRedis 时，可在端口 16379 提供独立的 Redis 实例。桌面 Ollama 快捷方式启动 11435，使用 D:\Ollama\models。

## 混合检索

知识问答和 Agent 的 search_knowledge 工具使用相同的混合检索入口。关键词一路采用二元切分与 BM25，按文档频率、词频和文档长度打分，对标题命中的词加权并召回前 12 条；Ollama 嵌入模型生成向量，以余弦相似度召回前 12 条正相似度候选；两路按 RRF 融合，单路贡献 1/(60+排名)，最终返回前 4 条。

先在运行 Ollama 的终端拉取嵌入模型：

    ollama pull bge-m3

生成模型 Qwen3 与嵌入模型 BGE-M3 分工不同。模型下载失败时，问答自动回退为关键词检索，并在 30 秒后允许重试。此时不能将实际运行模式视为混合检索。

本机启动默认跟随 start-local.ps1 的 OllamaUrl。标准端口 11434 时可运行：

    powershell.exe -ExecutionPolicy Bypass -File .\start-local.ps1 -OllamaUrl http://127.0.0.1:11434

可用 EMBEDDING_BASE_URL 独立配置 Ollama 根地址，用 EMBEDDING_MODEL 更换嵌入模型。Compose 已透传这两个变量。地址不含 /v1，接口为 /api/embed。

当前资料规模小，向量在 Java 内存中做精确余弦扫描。索引首次查询时批量构建，按内容复用向量，知识新增或修改后下一次查询补算，删除后从索引移除。重启应用会重新构建，首次请求可能较慢。更新期间使用同步快照保证向量与文档一致。

问答 JSON 新增 retrieval 字段。retrievalMode=hybrid-rrf 表示两路融合成功，keyword-fallback 表示嵌入不可用；keywordScore（带标题加权的 BM25 分数）、vectorScore、rrfScore 用来定位命中与融合原因。

运行 tools/test-hybrid.ps1 可验证模拟嵌入服务下的融合、语义候选、索引复用、增删改与离线回退。真实模型质量需另用标注问题集评估。

## 会话并发控制

普通问答和流式问答共用 Redis 会话锁。同一 sessionId 正在处理时，后续请求返回 HTTP 409，前端提示稍后重试。锁覆盖读取历史、模型调用、历史写入及交互记录保存，发送流式响应前释放。

锁的租期为 60 秒，每 15 秒尝试续期。Lua 脚本核对持有者令牌后续期或释放，并在追加历史时原子校验锁令牌。Redis 无法访问或租期丢失时，问答返回 HTTP 503。

## MySQL 业务表

景点、路线、知识、数字人和问答记录分别存入业务表。路线通过 route_stop 关联景点，并按 position 保存游览顺序。批量知识导入在一个事务中逐条插入，知识修改和反馈按记录 ID 加锁。仅关键词列表、展示信息和问答附带的检索结果等结构化字段保留 JSON。统计接口读取最近 600 条问答，更早的记录仍保存在数据库中。

首次启动时，应用在一个事务中迁移旧 guide_data 中的业务数据，同时记录迁移版本。旧数据集存在时优先采用旧库内容，缺失的数据集使用项目的初始化资料。旧表保留用于备份。全新数据库直接使用初始化资料，后续重启不会重新导入。
