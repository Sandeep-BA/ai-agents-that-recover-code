// Author: Sandeep Belgavi
package dev.belgavi.adk.product;

import com.google.genai.types.*;

/**
 * Provider configuration examples, NOT billing guarantees.
 * Verify the selected model supports its profile before a live run.
 */
public final class ThinkingProfiles {
  private ThinkingProfiles() {}
  public static GenerateContentConfig tokenBudget(int tokens) {
    if (tokens < 128 || tokens > 8192)
      throw new IllegalArgumentException("lab_budget_out_of_range");
    return GenerateContentConfig.builder().maxOutputTokens(4096)
        .thinkingConfig(ThinkingConfig.builder()
            .thinkingBudget(tokens).includeThoughts(false).build())
        .build();
  }
  public static GenerateContentConfig level(String value) {
    if (!value.equals("LOW") && !value.equals("HIGH"))
      throw new IllegalArgumentException("unsupported_lab_level");
    return GenerateContentConfig.builder().maxOutputTokens(4096)
        .thinkingConfig(ThinkingConfig.builder()
            .thinkingLevel(value).includeThoughts(false).build())
        .build();
  }
}
