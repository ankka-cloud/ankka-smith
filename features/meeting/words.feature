Feature: A person's words can be taken back
  What a seat says is kept as an utterance: the seat, its person once the seat is claimed, the
  time and the words. A person may take back their own words, which removes the words and leaves
  that something was said. The convener may remove the whole meeting.

  Background:
    Given an installation with the persons "Carol" and "Dev"
    And a meeting the smith attends, convened by "Carol"
    And "Carol" and "Dev" are present

  Scenario: what a seat says is kept as an utterance
    When "Dev" says "Smith, which services are running?"
    Then an utterance is kept with the seat, the person "Dev", the time and the words

  Scenario: words said from a seat before it was claimed become its person's
    Given a seat named "Sam" said "we should ask about stock" before anyone claimed it
    When "Dev" claims the seat named "Sam"
    Then that utterance is an utterance of "Dev"

  Scenario: a person takes back their words
    Given "Dev" said "Smith, which services are running?"
    When "Dev" takes back their words
    Then no utterance of "Dev" holds words
    And the meeting still shows that "Dev" said something at that time

  Scenario: an answer outlives the words it answered
    Given the smith answered a question "Dev" asked
    When "Dev" takes back their words
    Then the answer and its basis are kept
    And the question the answer names holds no words

  Scenario: a yes outlives its words
    Given the smith asked "Carol" whether to give an answer to the meeting
    And "Carol" said yes
    When "Carol" takes back their words
    Then no utterance of "Carol" holds words
    And the yes of "Carol" is kept with the answer

  Scenario: a person takes back only their own words
    Given "Carol" said "Smith, which services are running?"
    When "Dev" takes back the words of "Carol"
    Then "Dev" is refused
    And the utterance of "Carol" holds its words

  Scenario: the convener removes the whole meeting
    Given the smith answered a question "Dev" asked
    And the meeting has ended
    When "Carol" removes the meeting
    Then no utterance, answer or basis of the meeting is kept

  Scenario: a person reads the words the smith heard them say
    Given the meeting is in a speech venue
    And "Dev" said "Smith, which services are running?"
    When "Dev" reads their utterances
    Then "Dev" is given the words the smith heard

  Scenario: words heard are taken back as words typed are
    Given the meeting is in a speech venue
    And "Dev" said "Smith, which services are running?"
    When "Dev" takes back their words
    Then no utterance of "Dev" holds words
    And the meeting still shows that "Dev" said something at that time
