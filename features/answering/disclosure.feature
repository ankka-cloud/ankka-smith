Feature: What the meeting may hear
  An answer said to the meeting is said to everyone in it. So the smith gives an answer to the
  meeting only when every person present may make every reading in its basis, and no seat is
  unidentified. Otherwise the answer goes to the asker alone, and the meeting is told only that it
  did.

  Background:
    Given an installation with the persons "Carol" and "Dev"
    And the projects "shop" and "payroll", each with a running service
    And "Carol" may read the projects "shop" and "payroll"
    And "Dev" may read the project "shop"
    And "Dev" may not read the project "payroll"
    And a meeting the smith attends, convened by "Carol"
    And "Carol" and "Dev" are present

  Scenario: an answer everyone present may read is given to the meeting
    When "Carol" asks the smith which services of "shop" are running
    Then the answer is given to the meeting

  Scenario: an answer someone present may not read goes to the asker alone
    When "Carol" asks the smith which services of "payroll" are running
    Then the answer is given to the asker alone
    And the smith tells the meeting that it gave "Carol" an answer not everyone present may read
    And what the smith tells the meeting names nothing the answer holds

  Scenario: an answer given to the asker alone is read by nobody else
    Given the smith gave "Carol" an answer to the asker alone
    When "Dev" asks for that answer
    Then "Dev" is refused

  Scenario: an unidentified seat may read nothing
    Given an unidentified seat named "Sam" in the meeting
    When "Carol" asks the smith which services of "shop" are running
    Then the answer is given to the asker alone
    And the smith tells the meeting that the seat named "Sam" is an unidentified seat
    And the smith tells the meeting how a person claims a seat

  Scenario: an answer is given to the meeting again once the unidentified seat has left
    Given an unidentified seat named "Sam" in the meeting
    And the seat named "Sam" has left the meeting
    When "Carol" asks the smith which services of "shop" are running
    Then the answer is given to the meeting

  Scenario: who is present is decided when the answer is given, not when the question is asked
    Given "Carol" has asked the smith which services of "payroll" are running
    And "Dev" is the only other person present
    When the seat of "Dev" leaves the meeting before the answer is given
    Then the answer is given to the meeting

  Scenario: an answer a service gives differently to each person goes to the asker alone
    Given a service of "shop" has a reading operation "my orders" that answers for the person who reads it
    When "Carol" asks the smith what her orders are
    Then the answer is given to the asker alone
