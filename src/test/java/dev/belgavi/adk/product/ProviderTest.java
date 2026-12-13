// Author: Sandeep Belgavi
package dev.belgavi.adk.product;
import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class ProviderTest {
  @Test void explicitLiveDefaultsToGeminiWithoutLeakingCredential() {
    var c=ProviderModels.config(Map.of("MODEL_ID","selected-model","GOOGLE_API_KEY","synthetic-secret"));
    assertEquals("gemini",c.provider());assertFalse(c.toString().contains("synthetic-secret"));
  }
  @Test void missingCredentialsAndUnknownProvidersFailClosed() {
    assertThrows(IllegalArgumentException.class,()->ProviderModels.config(Map.of("MODEL_ID","x")));
    assertThrows(IllegalArgumentException.class,()->ProviderModels.config(Map.of("MODEL_PROVIDER","unknown","MODEL_ID","x")));
    assertThrows(IllegalArgumentException.class,()->ProviderModels.config(Map.of("MODEL_PROVIDER","bedrock","MODEL_ID","x")));
  }
  @Test void ollamaDefaultsToLoopbackAndRejectsPlaintextRemoteEndpoint() {
    assertEquals("http://127.0.0.1:11434",ProviderModels.config(Map.of("MODEL_PROVIDER","ollama","MODEL_ID","local-model")).endpoint());
    assertThrows(IllegalArgumentException.class,()->ProviderModels.config(Map.of("MODEL_PROVIDER","ollama","MODEL_ID","x","OLLAMA_API_BASE","http://example.com")));
  }
  @Test void schemasCannotInjectSqlAndDatabaseCredentialsAreNotPrinted() {
    assertThrows(IllegalArgumentException.class,()->new JdbcBackend("jdbc:postgresql://localhost/db","u","s","bad;drop"));
    assertFalse(new JdbcBackend("jdbc:postgresql://localhost/db","u","secret","book").toString().contains("secret"));
  }
  @Test void pinnedReferenceAdaptersConstructWithoutInvokingModels() throws Exception {
    Class<?> ollama;
    try { ollama=Class.forName("com.google.adk.models.OllamaBaseLM"); }
    catch(ClassNotFoundException e) { org.junit.jupiter.api.Assumptions.assumeTrue(false,"Requires public-reference profile");return; }
    assertInstanceOf(com.google.adk.models.BaseLlm.class,
        ollama.getConstructor(String.class,String.class).newInstance("synthetic-model","http://127.0.0.1:11434"));
    assertInstanceOf(com.google.adk.models.BaseLlm.class,
        Class.forName("com.google.adk.models.BedrockBaseLM").getConstructor(String.class).newInstance("synthetic-model"));
  }
}
