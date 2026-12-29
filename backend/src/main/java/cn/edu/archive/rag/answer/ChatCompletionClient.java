package cn.edu.archive.rag.answer;

public interface ChatCompletionClient {
    String complete(String systemPrompt, String userPrompt);
    String modelId();
}
