// Author: Sandeep Belgavi
package dev.belgavi.adk.product;

import java.nio.file.*;
import dev.belgavi.adk.LabSession;
import dev.belgavi.adk.product.SupportStore.Actor;

/** Local teaching product. No public listener, identity login, or real refunds. */
public final class ProductCli {
  public static void main(String[] args) throws Exception {
    if (args.length < 2) {
      System.out.println("Usage: ProductCli DIRECTORY COMMAND [KEY] [FAULT]");
      System.out.println("Commands: init, propose, live, plan, plan-live,");
      System.out.println("          approve, execute, status");
      return;
    }
    Path home = Path.of(args[0]); Files.createDirectories(home);
    String database = System.getenv("BOOK_DATABASE");
    boolean postgres = "postgres".equals(database);
    if (database != null && !postgres && !database.equals("sqlite"))
      throw new IllegalArgumentException("unsupported_database");
    String url=System.getenv("DBURL"), user=System.getenv("DBUSER"), password=System.getenv("DBPASSWORD");
    String schema=System.getenv().getOrDefault("BOOK_SCHEMA", "book_lab");
    var backend=postgres ? new JdbcBackend(url,user,password,schema) : JdbcBackend.sqlite(home.resolve("support.db"));
    var store = new SupportStore(backend);
    var provider = postgres ? new PaymentSandbox(new JdbcBackend(url,user,password,schema+"_provider"))
        : new PaymentSandbox(home.resolve("provider.db"));
    var actor = new Actor("demo", "local_operator", true);
    String key = args.length > 2 ? args[2] : "refund-1";
    switch (args[1]) {
      case "init" -> {
        store.seed(actor);
        store.remember(actor, "language", "English",
            System.currentTimeMillis() + 86400000);
        System.out.println(store.order(actor));
      }
      case "propose", "live", "plan", "plan-live" -> {
        var reader = new Actor("demo", "assistant", false);
        boolean live = args[1].contains("live");
        var agent = args[1].startsWith("plan")
            ? SupportAgents.planned(store, reader, key, live)
            : SupportAgents.create(store, reader, key, live);
        try (var session = postgres
            ? new LabSession(agent, new PostgresSessions(backend), key + "_" + args[1])
            : new LabSession(agent)) {
          String result = session.turn(
              "Investigate the synthetic book order; propose a remedy.");
          System.out.println(result);
          String digest = new ArtifactStore(home.resolve("artifacts"))
              .put(actor.tenant(), result);
          System.out.println("Evidence artifact: " + digest);
        }
      }
      case "approve" -> System.out.println(store.approve(actor, key));
      case "execute" -> {
        var fault = args.length > 3
            ? PaymentSandbox.Fault.valueOf(args[3])
            : PaymentSandbox.Fault.NONE;
        System.out.println(
            new ResolutionService(store, provider).execute(actor, key, fault));
      }
      case "status" -> {
        System.out.println(store.get(actor, key));
        System.out.println("Provider effects: " + provider.count());
        System.out.println("Order: " + store.order(actor));
      }
      default -> throw new IllegalArgumentException("unknown_command");
    }
  }
}
