// Author: Sandeep Belgavi
package dev.belgavi.depth;

import java.time.Instant;
import java.util.*;

/** Small lexical retrieval baseline. Filtering precedes ranking; no vector-search claim. */
public final class PolicyCatalog {
  public record Document(String tenant, String id, int version, Instant validUntil,
                         String text, int refundLimit) {}
  public record Citation(String id, int version) {}
  private final List<Document> documents;
  public PolicyCatalog(List<Document> documents) { this.documents = List.copyOf(documents); }
  public List<Document> search(String tenant, String query, Instant now, int limit) {
    if (tenant == null || query == null || query.length() > 1000 || limit < 1 || limit > 5)
      throw new IllegalArgumentException("invalid_search");
    Set<String> words = tokens(query);
    // Choose current versions before scoring: an old version cannot win by keyword stuffing.
    Map<String, Document> current = new HashMap<>();
    for (var d : documents) {
      if (!d.tenant().equals(tenant) || !d.validUntil().isAfter(now)) continue;
      current.merge(d.id(), d, (a,b) -> a.version() > b.version() ? a : b);
    }
    return current.values().stream()
        .filter(d -> score(words, d.text()) > 0)
        .sorted(Comparator.<Document>comparingInt(d -> score(words, d.text())).reversed()
            .thenComparing(Document::id))
        .limit(limit).toList();
  }
  public static Citation citation(Document d) { return new Citation(d.id(), d.version()); }
  private static Set<String> tokens(String text) {
    var result = new HashSet<>(Arrays.asList(text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")));
    result.remove(""); return result;
  }
  private static int score(Set<String> query, String text) {
    var words = tokens(text);
    return (int)query.stream().filter(words::contains).count();
  }
  public static PolicyCatalog fixture() {
    return new PolicyCatalog(List.of(
        new Document("alpha", "refund-policy", 1, Instant.parse("2020-01-01T00:00:00Z"),
            "refund return purchase", 9000),
        new Document("alpha", "refund-policy", 2, Instant.parse("2099-01-01T00:00:00Z"),
            "refund return purchase requires human approval", 2000),
        new Document("beta", "refund-policy", 9, Instant.parse("2099-01-01T00:00:00Z"),
            "refund return purchase beta only", 8000)));
  }
}
