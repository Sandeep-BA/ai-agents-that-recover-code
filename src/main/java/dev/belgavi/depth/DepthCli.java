// Author: Sandeep Belgavi
package dev.belgavi.depth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.adk.sessions.Session;
import java.nio.file.Path;
import java.util.*;

public final class DepthCli {
  private static final ObjectMapper JSON=new ObjectMapper();
  public static PlanContract.Request request(String scenario) {
    return switch(scenario) {
      case "lookup" -> new PlanContract.Request("alpha","What is the refund policy?",false,true,0,2);
      case "refund" -> new PlanContract.Request("alpha","Draft a refund proposal.",true,true,500,2);
      case "missing" -> new PlanContract.Request("alpha","Refund with missing order evidence.",true,false,500,2);
      case "over-limit" -> new PlanContract.Request("alpha","Refund a large amount.",true,true,3000,2);
      default -> throw new IllegalArgumentException("scenario: lookup|refund|missing|over-limit");
    };
  }
  public static void main(String[] args) throws Exception {
    String command=args.length==0?"all":args[0];
    Object result=switch(command) {
      case "plan" -> PlanningLab.run(request(args.length>1?args[1]:"refund"),false,3);
      case "exhaust" -> PlanningLab.run(request("refund"),true,3);
      case "scopes" -> NativeServicesLab.scopes();
      case "memory" -> NativeServicesLab.memory();
      case "artifacts" -> NativeServicesLab.artifacts();
      case "checkpoint-write" -> {
        var store=new SessionCheckpoint(Path.of(args[1]));
        yield Map.of("revision",store.save(Session.builder("session-1").appName("depth")
            .userId("alpha").state(Map.of("draft","awaiting review")).build(),0));
      }
      case "checkpoint-read" -> {
        var found=new SessionCheckpoint(Path.of(args[1])).load("depth","alpha","session-1").orElseThrow();
        yield Map.of("revision",found.revision(),"state",found.session().state());
      }
      case "all" -> {
        var out=new LinkedHashMap<String,Object>();
        for(var scenario:List.of("lookup","refund","missing","over-limit"))
          out.put(scenario,PlanningLab.run(request(scenario),false,3));
        out.put("exhaustion",PlanningLab.run(request("refund"),true,3));
        out.put("scopes",NativeServicesLab.scopes());
        out.put("memory",NativeServicesLab.memory());
        out.put("artifacts",NativeServicesLab.artifacts());
        yield out;
      }
      default -> throw new IllegalArgumentException("Unknown lab command");
    };
    System.out.println(JSON.writerWithDefaultPrettyPrinter().writeValueAsString(result));
  }
}
