package com.knowledgerag.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 全部可调参数。密钥只从环境变量进来，默认值方便本地把服务先跑起来。
 */
@ConfigurationProperties(prefix = "rag")
public class RagProperties {

    private final Model embedding = new Model();
    private final Model chat = new Model();
    private final Chunk chunk = new Chunk();
    private final Retrieve retrieve = new Retrieve();
    private final Store store = new Store();

    public Model getEmbedding() {
        return embedding;
    }

    public Model getChat() {
        return chat;
    }

    public Chunk getChunk() {
        return chunk;
    }

    public Retrieve getRetrieve() {
        return retrieve;
    }

    public Store getStore() {
        return store;
    }

    public static class Model {
        private String baseUrl = "https://api.openai.com/v1";
        private String apiKey = "";
        private String model = "";

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
        }
    }

    public static class Chunk {
        private int maxChars = 800;
        private int overlapChars = 100;

        public int getMaxChars() {
            return maxChars;
        }

        public void setMaxChars(int maxChars) {
            this.maxChars = maxChars;
        }

        public int getOverlapChars() {
            return overlapChars;
        }

        public void setOverlapChars(int overlapChars) {
            this.overlapChars = overlapChars;
        }
    }

    public static class Retrieve {
        private int topK = 4;

        public int getTopK() {
            return topK;
        }

        public void setTopK(int topK) {
            this.topK = topK;
        }
    }

    public static class Store {
        private String path = "data/vector-store.json";

        public String getPath() {
            return path;
        }

        public void setPath(String path) {
            this.path = path;
        }
    }
}
