# knowledge-rag

一个给 Java 后端工程师看的最小 RAG（检索增强生成）示例。

你可以用它把「文档怎么变成可检索的向量」和「问题怎么变成带引用的回答」两条链路走通。第一版故意保持小：Markdown / 纯文本、按标题分段、OpenAI 兼容的 HTTP 接口、一个本地 JSON 向量库。没有账号体系，没有 Agent，没有混合检索。

## 两条流水线

```
离线（入库）
  POST /api/documents
    → TextCleaner          统一换行、去掉多余空行
    → TextChunker          按标题 / 段落切开，超长再按句切，带一点重叠
    → EmbeddingClient      POST {baseUrl}/embeddings
    → VectorStore          覆盖写入该文档的全部分块

在线（检索，不生成）
  POST /api/retrieve
    → 把问题向量化
    → 余弦相似度 Top-K
    → 只返回 chunks + score + 来源

在线（问答）
  POST /api/ask
    → 先走上面的检索
    → GroundedPrompt       只根据上下文回答；不够就说不知道
    → ChatClient           POST {baseUrl}/chat/completions
    → answer + citations
```

重新入库会换掉该文档的全部分块，不会把新旧块混在一起：

- 不传 `id`：按文件名找到已有文档，沿用原来的 id，只替换分块
- 传入已有 `id`：替换这份文档的内容
- 文件名在库里是唯一的。同一个文件名配了一个新 id 时，旧文档会被删掉

每个分块都会带上它所属的标题，所以单独拿出来看也知道它在哪一节。列表、详情、删除用来确认库里到底有什么。

## 代码地图

| 包 | 做什么 |
| --- | --- |
| `ingest` | 清洗、接收文档、决定文档 id |
| `chunk` | 标题 / 段落分块 |
| `embed` | `EmbeddingClient`，以及 OpenAI 兼容实现 |
| `store` | `VectorStore`、内存实现、JSON 文件实现、余弦相似度 |
| `retrieve` | 只检索，不调用对话模型 |
| `qa` | 提示词、对话客户端、问答 |
| `api` | HTTP 接口 |
| `config` | 环境变量，以及把上面这些 Bean 接起来 |

依赖关系集中在 `RagConfig`。要换向量库或模型客户端，改那里的 Bean，并实现对应接口。

## 环境

需要 JDK 17+ 和 Maven 3.9+。

复制 `.env.example` 里的变量到 shell（不要把真密钥提交进 git）：

```bash
set -a
source .env.example
set +a
```

| 变量 | 作用 | 默认 |
| --- | --- | --- |
| `RAG_API_KEY` | 向量接口的 Bearer token | 空（调用时会失败） |
| `RAG_EMBEDDING_BASE_URL` | 向量接口根路径，**以 `/v1` 结尾，不要带 `/embeddings`** | `https://api.openai.com/v1` |
| `RAG_EMBEDDING_MODEL` | 向量模型名 | `text-embedding-3-small` |
| `RAG_CHAT_BASE_URL` | 对话接口根路径。不设则沿用向量的 base URL | 同向量 |
| `RAG_CHAT_API_KEY` | 对话接口密钥。不设则沿用 `RAG_API_KEY` | 同向量 |
| `RAG_CHAT_MODEL` | 对话模型名 | `gpt-4o-mini` |
| `RAG_STORE_PATH` | JSON 向量库文件 | `data/vector-store.json` |
| `RAG_CHUNK_MAX_CHARS` | 每块大约多少字符 | `800` |
| `RAG_CHUNK_OVERLAP_CHARS` | 超长段落切开时的重叠字符数 | `100` |
| `RAG_TOP_K` | 未传 `topK` 时的检索条数 | `4` |
| `PORT` | HTTP 端口 | `8080` |

只要服务实现了 OpenAI 的 `/embeddings` 和 `/chat/completions`，就可以把 base URL 指过去。例如本机 [Ollama](https://ollama.com) 的 OpenAI 兼容模式（它不校验密钥，但本程序要求密钥非空，填一个占位即可）：

```bash
export RAG_API_KEY=ollama
export RAG_EMBEDDING_BASE_URL=http://localhost:11434/v1
export RAG_EMBEDDING_MODEL=nomic-embed-text
export RAG_CHAT_MODEL=qwen2.5:7b
```

换了向量模型之后，旧向量的维度对不上。删掉 `data/vector-store.json`，或先 `DELETE` 旧文档，再重新入库。

## 运行

```bash
mvn test          # 不需要密钥。分块、检索、问答（模型客户端是假的）都会跑
mvn spring-boot:run
```

也可以 `chmod +x scripts/smoke.sh && ./scripts/smoke.sh`，它就是跑一遍 `mvn test`。

服务起来后，浏览器打开：

```text
http://localhost:8080/
```

左侧上传 `.md` / `.txt` 并管理文档，右侧提问看答案和引用来源。没有独立前端工程，页面就是 Spring Boot 托管的静态资源。

也可以先用接口确认服务在听：

```bash
curl -s http://localhost:8080/api/health
```

命令行流程（和页面走同一套 API）：

```bash
# 1. 入库。同一个 filename 再传一次会替换旧分块，文档 id 保持不变。
curl -s -X POST http://localhost:8080/api/documents \
  -F "file=@samples/rag-intro.md" \
  -F "title=RAG 介绍"

curl -s -X POST http://localhost:8080/api/documents \
  -F "file=@samples/team-faq.md" \
  -F "title=团队约定"

# 也可以直接贴 Markdown：
curl -s -X POST http://localhost:8080/api/documents \
  -H 'Content-Type: application/json' \
  -d '{"filename":"notes.md","title":"笔记","content":"# 标题\n\n这里是正文。"}'

# 2. 看看库里有什么
curl -s http://localhost:8080/api/documents
curl -s http://localhost:8080/api/documents/替换成上一步返回的id

# 3. 只检索，不生成答案
curl -s -X POST http://localhost:8080/api/retrieve \
  -H 'Content-Type: application/json' \
  -d '{"question":"离线流水线有哪些步骤？","topK":3}'

# 4. 检索 + 回答。citations 里是用到的分块
curl -s -X POST http://localhost:8080/api/ask \
  -H 'Content-Type: application/json' \
  -d '{"question":"默认分块上限是多少？"}'

# 5. 删掉一份文档及其分块
curl -s -X DELETE http://localhost:8080/api/documents/替换成id
```

`/retrieve` 的响应里只有 `chunks`（含 `docId`、`title`、`filename`、`chunkIndex`、`score`、`text`），没有 `answer`。`/ask` 在此基础上多一个 `answer` 和 `citations`。

样例 `samples/rag-intro.md`、`samples/team-faq.md` 可以用这些问题试：

- 离线流水线有哪些步骤？
- 默认分块上限是多少？
- `/retrieve` 和 `/ask` 有什么区别？
- 发布窗口是哪天？

样例里的 `<!-- smoke:... -->` 注释是给本地单测定位片段用的，没有模型密钥时测试也能判断检索是否命中。不影响你用中文提问。

详情接口会返回分块原文，但不会把向量回传。向量只躺在 `RAG_STORE_PATH` 那个 JSON 文件里。

## 向量库以后怎么换

v1 的 `FileVectorStore` 把文档放在内存里做余弦相似度，每次写入再把整库刷到一个 JSON 文件。够用来学习和本地演示，文档一多就会慢，也没有过滤和副本。

换成别的库时，实现 `VectorStore` 这几个方法即可：

- `upsert`：按文档覆盖全部分块（重新入库不能留下旧块）
- `find` / `findByFilename` / `list` / `delete`
- `search`：查询向量进来，返回带分数的 `ScoredChunk`

然后在 `RagConfig.vectorStore` 里把 `FileVectorStore` 换成新的 Bean。入库和问答都不要直接依赖 JSON 文件或某家向量数据库的 SDK。

分数是余弦相似度，大约在 -1 到 1，越大越接近。这里没有重排序模型。

## 测试

`mvn test` 覆盖：

- 分块：标题、代码围栏里的 `#`、段落合并、超长重叠、句号优先
- JSON 向量库重启后还能检索，删除会落盘
- `/retrieve` 不调用对话模型
- `/ask` 的系统提示里包含 “only from the provided context” 和 “say you don't know”，并带回引用
- 用假的向量客户端把 `samples/` 走通检索

没有外网密钥时，这样就已经能确认流水线是接上的。有密钥时再用上面的 curl 看真实回答。

## 不做的事（v1）

多租户和登录、Agent 工作流、关键词 + 向量的混合检索、知识图谱、集群、微调。PDF 先不支持，接口会明确拒绝。`Dockerfile` 只是一个单阶段构建加 JRE 运行的可选镜像：

```bash
docker build -t knowledge-rag .
docker run --rm -p 8080:8080 \
  -e RAG_API_KEY \
  -e RAG_EMBEDDING_BASE_URL \
  -e RAG_EMBEDDING_MODEL \
  -e RAG_CHAT_MODEL \
  -v rag-data:/data \
  knowledge-rag
```

## English

Minimal RAG for learning, not a platform. Offline: upload Markdown or text, clean, chunk by heading and paragraph, embed through any OpenAI-compatible `/embeddings` endpoint, store vectors in a local JSON file. Online: `POST /api/retrieve` returns chunks, scores, and sources only; `POST /api/ask` calls `/chat/completions` with a prompt that must answer only from that context and say it does not know when the context is insufficient.

Configure `RAG_API_KEY`, `RAG_EMBEDDING_BASE_URL`, `RAG_EMBEDDING_MODEL`, and `RAG_CHAT_MODEL` (see `.env.example`). Run `mvn test`, then `mvn spring-boot:run`, open `http://localhost:8080/` for the ingest + ask page, or hit `/ask` with curl. Re-ingesting the same filename replaces that document's chunks. Swap the store later by implementing `VectorStore` and changing the bean in `RagConfig`.
