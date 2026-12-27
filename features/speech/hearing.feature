Feature: The smith hears a meeting held in speech
  In a speech venue what a seat says arrives as sound. The smith hears it, keeps the words heard as
  that seat's utterance, and keeps no sound. It recognises no voice: the seat a sound came from is
  the venue's report, and what the smith itself speaks is never a seat's.

  Background:
    Given an installation with the persons "Carol" and "Dev"
    And a meeting in a speech venue the smith attends, convened by "Carol"
    And "Carol" and "Dev" are present

  Scenario: what a seat says in a speech venue is kept as an utterance of the words heard
    When "Dev" says "Smith, which services are running?"
    Then an utterance is kept with the seat, the person "Dev", the time and the words heard

  Scenario: the sound of what a seat says is never kept
    Given "Dev" said "Smith, which services are running?"
    When "Carol" ends the meeting
    Then no sound of what "Dev" said is kept

  Scenario: what two seats say at once is kept as two utterances
    When "Carol" says "we should ask about stock" while "Dev" says "Smith, which services are running?"
    Then an utterance of "Carol" holds the words "we should ask about stock"
    And an utterance of "Dev" holds the words "Smith, which services are running?"

  Scenario: what the smith says is never heard as a seat's utterance
    Given the seat of "Dev" gives the sound of what the smith speaks back to the meeting
    When the smith speaks a reply to the meeting
    Then no utterance of "Dev" holds words of that reply

  Scenario: speech the smith cannot make out is kept without words and is not replied to
    When "Dev" says something the smith cannot make out
    Then an utterance of "Dev" is kept without words
    And the smith replies nothing
    And the smith makes no reading

  Scenario: a sound the venue reports from no seat is an unidentified seat's
    When the speech venue reports the sound of "Smith, which services are running?" from no seat
    Then an utterance of an unidentified seat holds the words "Smith, which services are running?"
    And the smith makes no reading
