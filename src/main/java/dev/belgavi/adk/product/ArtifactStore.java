// Author: Sandeep Belgavi
package dev.belgavi.adk.product;

import java.nio.file.*;
import java.security.*;
import java.util.HexFormat;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Content-addressed local evidence; no arbitrary model-supplied paths. */
public final class ArtifactStore {
  private final Path root;
  public ArtifactStore(Path root) { this.root = root.toAbsolutePath(); }
  public String put(String tenant, String text) throws IOException {
    if (!SupportStore.safe(tenant) || text == null
        || text.length() > 100000)
      throw new IllegalArgumentException("invalid_artifact");
    byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
    final String digest;
    try {
      digest = HexFormat.of().formatHex(
          MessageDigest.getInstance("SHA-256").digest(bytes));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
    Path folder = root.resolve(tenant);
    Files.createDirectories(folder);
    Path target = folder.resolve(digest + ".txt");
    try {
      Files.write(target, bytes, StandardOpenOption.CREATE_NEW);
    } catch (FileAlreadyExistsException duplicate) {
      if (!MessageDigest.isEqual(Files.readAllBytes(target), bytes))
        throw new IOException("artifact_integrity_error");
    }
    return digest;
  }
}
