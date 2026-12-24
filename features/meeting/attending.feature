Feature: The smith attends a meeting
  A person of the installation invites the smith to a meeting and is that meeting's convener. The
  smith attends from then until the meeting ends, says what it is when it arrives, and hears
  nothing once the meeting has ended.

  Background:
    Given an installation with a person "Carol"

  Scenario: a person who invites the smith to a meeting is its convener
    When "Carol" invites the smith to a meeting in a text venue
    Then the smith attends the meeting
    And "Carol" is the convener of the meeting

  Scenario: someone who is not a person of the installation cannot invite the smith
    When someone who is not a person of the installation invites the smith to a meeting in a text venue
    Then the invitation is refused
    And the smith attends no meeting

  Scenario: the smith says what it is when it arrives
    Given "Carol" has invited the smith to a meeting in a text venue
    When the smith arrives at the meeting
    Then the smith tells the meeting that it is the smith
    And the smith tells the meeting that it answers only a person who has claimed a seat
    And the smith tells the meeting how a person claims a seat

  Scenario: the meeting ends when its convener ends it
    Given a meeting the smith attends, convened by "Carol"
    When "Carol" ends the meeting
    Then the meeting has ended
    And the smith no longer attends the meeting

  Scenario: the meeting ends when its last seat leaves
    Given a meeting the smith attends, convened by "Carol"
    When the last seat leaves the meeting
    Then the meeting has ended

  Scenario: only the convener ends a meeting
    Given a meeting the smith attends, convened by "Carol"
    And a person "Dev" who is present
    When "Dev" ends the meeting
    Then "Dev" is refused
    And the smith attends the meeting

  Scenario: a meeting that has ended hears nothing
    Given a meeting convened by "Carol" that has ended
    When a seat says "Smith, what is running?"
    Then no utterance is kept
    And the smith replies nothing
