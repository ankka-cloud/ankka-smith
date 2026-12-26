Feature: When the smith replies
  A meeting has a way of addressing, which decides which utterances the smith replies to. It is
  "by name" unless the convener says otherwise, and the convener may change it while the meeting
  goes on. The smith hears every utterance and keeps it, whether or not it replies.

  Background:
    Given an installation with the persons "Carol" and "Dev"
    And a meeting the smith attends, convened by "Carol"
    And "Carol" and "Dev" are present

  Scenario: a meeting is addressed by name unless its convener says otherwise
    Then the way of addressing of the meeting is "by name"

  Scenario Outline: the way of addressing decides which utterances the smith replies to
    Given the way of addressing of the meeting was set to <way>
    When "Dev" says <utterance>
    Then the smith <reply>

    Examples:
      | way                      | utterance                                                      | reply          |
      | "by name"                | a question that names the smith                                | replies        |
      | "by name"                | a follow-up that does not name the smith                       | replies nothing |
      | "by name"                | a question to "Carol"                                          | replies nothing |
      | "by name and follow-ups" | a question that names the smith                                | replies        |
      | "by name and follow-ups" | a follow-up that does not name the smith                       | replies        |
      | "by name and follow-ups" | a question to "Carol"                                          | replies nothing |
      | "by judgement"           | a question the smith judges is asked of it, without its name   | replies        |
      | "by judgement"           | a question to "Carol"                                          | replies nothing |

  Scenario: the convener changes the way of addressing while the meeting goes on
    When "Carol" sets the way of addressing of the meeting to "by name and follow-ups"
    Then the way of addressing of the meeting is "by name and follow-ups"

  Scenario: the convener sets the way of addressing with the invitation
    When "Carol" invites the smith to a meeting in a text venue with the way of addressing "by judgement"
    Then the way of addressing of that meeting is "by judgement"

  Scenario: only the convener changes the way of addressing
    When "Dev" sets the way of addressing of the meeting to "by judgement"
    Then "Dev" is refused
    And the way of addressing of the meeting is "by name"

  Scenario: an utterance the smith does not reply to is still kept
    When "Dev" says a question to "Carol"
    Then the utterance is kept
    And the smith replies nothing
