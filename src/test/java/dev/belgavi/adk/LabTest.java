// Author: Sandeep Belgavi
package dev.belgavi.adk;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class LabTest {
  @Test
  void validatesIdentifiersAndMissingCases() {
    var tools = new HelpDeskTools();
    assertEquals("invalid_id", tools.lookupCase("../../secret").get("error"));
    assertEquals("not_found", tools.lookupCase("CASE-9999").get("error"));
    assertEquals("resolved", tools.lookupCase("CASE-1002").get("status"));
  }

  @Test
  void everyLessonRunsThroughSdk() {
    for (int lesson = 1; lesson <= 10; lesson++) {
      try (var session = new LabSession(LessonAgents.create(lesson, false))) {
        assertFalse(session.turn("Look up CASE-1001").isBlank(), "lesson " + lesson);
        if (lesson == 5)
          assertTrue(session.state().get("answer").toString().contains("export_denied"));
        if (lesson == 6 || lesson == 10)
          assertTrue(session.state().get("answer").toString().contains("open"));
        if (lesson == 7) assertTrue(session.state().containsKey("policy_result"));
      }
    }
  }

  @Test
  void stateIsSessionLocal() {
    try (var first = new LabSession(LessonAgents.create(4, false));
        var second = new LabSession(LessonAgents.create(4, false))) {
      first.turn("Select CASE-1002");
      assertTrue(first.turn("Recall").contains("CASE-1002"));
      assertTrue(second.turn("Recall").contains("none"));
    }
  }

  @Test
  void missingCaseSurvivesRunner() {
    try (var session = new LabSession(LessonAgents.create(9, false))) {
      assertTrue(session.turn("Look up CASE-9999").contains("not_found"));
    }
  }

  @Test
  void loopStopsAfterTwoReviews() {
    try (var session = new LabSession(LessonAgents.create(8, false))) {
      String answer = session.turn("Review");
      assertEquals(2, answer.split("Offline review:", -1).length - 1);
    }
  }

  @Test
  void failedSelectionDoesNotOverwriteState() {
    try (var session = new LabSession(LessonAgents.create(4, false))) {
      session.turn("Select CASE-1002");
      session.turn("Select CASE-9999");
      assertTrue(session.turn("Recall").contains("CASE-1002"));
    }
  }
}
