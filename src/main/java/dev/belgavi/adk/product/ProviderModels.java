// Author: Sandeep Belgavi
package dev.belgavi.adk.product;

import com.google.adk.models.BaseLlm;
import com.google.adk.models.Gemini;
import java.net.URI;
import java.util.Locale;
import java.util.Map;

/** Public-reference adapter seam. Explicit live mode defaults to Gemini. */
public final class ProviderModels {
  private ProviderModels() {}
  public record Config(String provider, String model, String endpoint) {}
  public static Config config(Map<String,String> env) {
    String provider=env.getOrDefault("MODEL_PROVIDER", "gemini").toLowerCase(Locale.ROOT);
    if (!java.util.Set.of("gemini","ollama","bedrock").contains(provider))
      throw new IllegalArgumentException("unsupported_provider");
    String model=env.getOrDefault("MODEL_ID", env.get("GOOGLE_MODEL"));
    if (model==null || model.isBlank()) throw new IllegalArgumentException("MODEL_ID_required");
    String endpoint=provider.equals("ollama")
        ? env.getOrDefault("OLLAMA_API_BASE","http://127.0.0.1:11434") : env.get("BEDROCK_URL");
    if (endpoint!=null) {
      URI uri=URI.create(endpoint);
      boolean local=java.util.Set.of("localhost","127.0.0.1","[::1]").contains(uri.getHost()==null?"":uri.getHost());
      if (uri.getHost()==null || uri.getUserInfo()!=null || uri.getQuery()!=null
          || !("https".equals(uri.getScheme()) || (provider.equals("ollama") && local && "http".equals(uri.getScheme()))))
        throw new IllegalArgumentException("trusted_https_or_local_ollama_endpoint_required");
    }
    if (provider.equals("gemini") && blank(env.get("GOOGLE_API_KEY")))
      throw new IllegalArgumentException("GOOGLE_API_KEY_required");
    if (provider.equals("bedrock") && java.util.stream.Stream.of("BEDROCK_API_KEY","AWS_BEARER_TOKEN_BEDROCK","BEDROCK_BEARER_TOKEN","BEDROCK_TOKEN").allMatch(k->blank(env.get(k))))
      throw new IllegalArgumentException("bedrock_bearer_token_required_by_reference_adapter");
    return new Config(provider,model,endpoint);
  }
  private static boolean blank(String s) { return s==null||s.isBlank(); }
  public static BaseLlm live() {
    var env=System.getenv(); var c=config(env);
    if (c.provider().equals("gemini")) return new Gemini(c.model(),env.get("GOOGLE_API_KEY"));
    String type=c.provider().equals("ollama") ? "OllamaBaseLM" : "BedrockBaseLM";
    try {
      var klass=Class.forName("com.google.adk.models."+type).asSubclass(BaseLlm.class);
      return c.endpoint()==null ? klass.getConstructor(String.class).newInstance(c.model())
          : klass.getConstructor(String.class,String.class).newInstance(c.model(),c.endpoint());
    } catch (ReflectiveOperationException e) {
      throw new IllegalStateException("Build the pinned public reference and use -Ppublic-reference; see PROVIDERS.md",e);
    }
  }
}
