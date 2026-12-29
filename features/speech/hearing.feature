Feature: The smith hears a meeting held in speech
  A speech venue hears what each seat says and tells the smith the words. The smith keeps the
  words heard as that seat's utterance and is never given sound. It recognises no voice: the seat
  words came from is the venue's report, and what the smith itself speaks is never a seat's.

  Background:
    Given an installation with the persons "Carol", "Dev" and "Eve"
    And a meeting in a speech venue the smith attends, convened by "Carol"
    And "Carol" and "Dev" are present

  Scenario: what a seat says in a speech venue is kept as an utterance of the words heard
    When "Dev" says "Smith, which services are running?"
    Then an utterance is kept with the seat, the person "Dev", the time and the words heard

  Scenario: the smith refuses sound
    When the speech venue gives the smith the sound of what "Dev" said
    Then the speech venue is refused
    And no utterance is kept

  Scenario: what two seats say at once is kept as two utterances
    When "Carol" says "we should ask about stock" while "Dev" says "Smith, which services are running?"
    Then an utterance of "Carol" holds the words "we should ask about stock"
    And an utterance of "Dev" holds the words "Smith, which services are running?"

  Scenario: what the smith says is never heard as a seat's utterance
    Given the speech venue hears what the smith speaks from the seat of "Dev"
    When the smith speaks a reply to the meeting
    Then no utterance of "Dev" holds words of that reply

  Scenario: what the smith was stopped saying is never heard as a seat's utterance
    Given the speech venue hears what the smith speaks from the seat of "Dev"
    When "Carol" stops the smith before it has said the whole of a word
    Then no utterance of "Dev" holds words of that reply

  Scenario: the smith's own question heard back says yes to nothing
    Given the smith asked "Carol" whether "Eve" may read what the meeting was given while "Eve" was not present
    When the speech venue reports the smith's question from the seat of "Carol", with the name "Smyth"
    Then "Carol" has said no yes

  Scenario: speech the smith cannot make out is kept without words and is not replied to
    When "Dev" says something the smith cannot make out
    Then an utterance of "Dev" is kept without words
    And the smith replies nothing
    And the smith makes no reading

  Scenario: words the venue reports from no seat are an unidentified seat's
    When the speech venue reports the words "Smith, which services are running?" from no seat
    Then an utterance of an unidentified seat holds the words "Smith, which services are running?"
    And the smith makes no reading
