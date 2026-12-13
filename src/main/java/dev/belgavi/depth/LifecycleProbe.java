// Author: Sandeep Belgavi
package dev.belgavi.depth;

import com.google.adk.agents.*;
import com.google.adk.events.Event;
import com.google.adk.models.*;
import com.google.adk.plugins.BasePlugin;
import com.google.genai.types.Content;
import io.reactivex.rxjava3.core.*;
import java.util.*;

/** Records phase names only: no prompts, credentials, customer data or model reasoning. */
public final class LifecycleProbe extends BasePlugin {
  private final List<String> phases = Collections.synchronizedList(new ArrayList<>());
  public LifecycleProbe() { super("lifecycle_probe"); }
  public List<String> snapshot() { synchronized(phases) { return List.copyOf(phases); } }
  @Override public Maybe<Content> beforeRunCallback(InvocationContext c) {
    phases.add("run.start"); return Maybe.empty();
  }
  @Override public Maybe<LlmResponse> beforeModelCallback(CallbackContext c, LlmRequest.Builder r) {
    phases.add("model.start"); return Maybe.empty();
  }
  @Override public Maybe<LlmResponse> afterModelCallback(CallbackContext c, LlmResponse r) {
    phases.add("model.end"); return Maybe.empty();
  }
  @Override public Maybe<Event> onEventCallback(InvocationContext c, Event e) {
    phases.add("event"); return Maybe.empty();
  }
  @Override public Completable afterRunCallback(InvocationContext c) {
    phases.add("run.end"); return Completable.complete();
  }
  @Override public Completable onRunErrorCallback(InvocationContext c, Throwable e) {
    phases.add("run.error"); return Completable.complete();
  }
}
