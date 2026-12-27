Feature: The smith speaks in a meeting held in speech
  In a speech venue the smith speaks its replies: it gives the venue their words, with marks that
  say how they are spoken, and the venue speaks them. An answer given to the meeting is spoken; an
  answer given to the asker alone is not. The smith waits for a seat to finish, and stops when a
  seat speaks. Every reply is also kept in words, whole, whatever part of it was spoken.

  Background:
    Given an installation with the persons "Carol" and "Dev"
    And the projects "shop" and "payroll", each with a running service
    And "Carol" may read the projects "shop" and "payroll"
    And "Dev" may read the project "shop"
    And "Dev" may not read the project "payroll"
    And a meeting in a speech venue the smith attends, convened by "Carol"
    And "Carol" and "Dev" are present

  Scenario: an answer given to the meeting is spoken
    When "Carol" asks the smith which services of "shop" are running
    Then the answer is given to the meeting
    And the answer is spoken to the meeting

  Scenario: an answer given to the asker alone is not spoken
    When "Carol" asks the smith which services of "payroll" are running
    Then the answer is given to the asker alone
    And the answer is not spoken
    And the smith tells the meeting that it gave "Carol" an answer not everyone present may read
    And what the smith speaks names nothing the answer holds

  Scenario: a spoken answer keeps its basis and does not speak it
    When "Dev" asks the smith which services of "shop" are running
    Then the basis lists a reading of the services of "shop", made as "Dev"
    And the basis is not spoken

  Scenario: the smith says that it is reading when an answer is not ready soon
    Given "Carol" has asked the smith which services of "shop" are running
    When "3" seconds pass and the answer is not ready
    Then the smith tells the meeting once that it is reading

  Scenario: the smith waits for a seat to finish before it speaks
    Given "Carol" has asked the smith which services of "shop" are running
    And "Dev" is speaking
    When the answer is ready
    Then the smith speaks the answer after "Dev" finishes and not before

  Scenario: the smith stops speaking when a seat speaks
    Given the smith is speaking an answer to a question of "Carol" to the meeting
    When "Dev" says "wait"
    Then the smith stops speaking within "1" second

  Scenario: a reply the smith stopped speaking is kept whole
    Given the smith stopped speaking an answer to a question of "Carol" when "Dev" said "wait"
    When "Carol" reads the answer
    Then the answer holds all its words
    And the answer shows how much of it was spoken

  Scenario: marks change how a reply is spoken and never its words
    Given the smith answered a question "Carol" asked
    When "Carol" reads the answer
    Then the words the speech venue was given to speak, without their marks, are the words of the answer

  Scenario: what a system gives is spoken as words and never as marks
    Given a service of "shop" has a reading operation "latest note" that gives words that hold marks
    When "Carol" asks the smith what the latest note says
    Then the speech venue is given no marks the smith did not make
