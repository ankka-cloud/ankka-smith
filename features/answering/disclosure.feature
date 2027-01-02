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
    And the smith makes no reading as "Dev"
    And the smith tells "Carol" that "Dev" may not read the answer
    And the smith asks "Carol" whether to give the answer to the meeting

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
    And the smith asks "Carol" whether to give the answer to the meeting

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

  Scenario: the asker's yes gives the meeting an answer that was given to them alone
    Given the smith gave "Carol" an answer to the asker alone
    And the smith asked "Carol" whether to give the answer to the meeting
    When "Carol" says yes
    Then the answer is given to the meeting
    And the yes of "Carol" is kept with the answer

  Scenario: an answer stays with the asker alone without the asker's yes
    Given the smith gave "Carol" an answer to the asker alone
    And the smith asked "Carol" whether to give the answer to the meeting
    When "Carol" says no
    Then the answer is given to the asker alone

  Scenario: only the asker's yes gives the meeting an answer given to them alone
    Given the smith gave "Carol" an answer to the asker alone
    And the smith asked "Carol" whether to give the answer to the meeting
    When "Dev" says yes
    Then the answer is given to the asker alone

  Scenario: an answer goes to the asker alone when the installation cannot say who may read it
    Given the installation cannot say whether "Dev" may make a reading of "late orders" of a service of "shop"
    When "Carol" asks the smith how many orders are late
    Then the answer is given to the asker alone

  Scenario: an answer that names the asker's projects is given to the meeting when everyone present may read each of them
    When "Dev" asks the smith which projects there are
    Then the answer is given to the meeting

  Scenario: an answer that names a project someone present may not read goes to the asker alone
    When "Carol" asks the smith which projects there are
    Then the answer is given to the asker alone
    And what the smith tells the meeting names nothing the answer holds

  Scenario: an answer that follows an answer given to the asker alone goes to the asker alone
    Given the smith gave "Carol" an answer about the services of "payroll" to the asker alone
    When "Carol" asks the smith which of those services of "shop" are running
    Then the answer is given to the asker alone

  Scenario: a yes that does not name the smith gives the meeting nothing
    Given the smith gave "Carol" an answer to the asker alone
    And the smith asked "Carol" whether to give the answer to the meeting
    When "Carol" says yes without the name of the smith
    Then the answer is given to the asker alone

  Scenario: a yes heard in part gives the meeting nothing
    Given the meeting is in a speech venue
    And the smith gave "Carol" an answer to the asker alone
    And the smith asked "Carol" whether to give the answer to the meeting
    When part of a yes is heard from the seat of "Carol"
    Then the answer is given to the asker alone

  Scenario: a yes with other words gives the meeting nothing in a speech venue
    Given the meeting is in a speech venue
    And the smith gave "Carol" an answer to the asker alone
    And the smith asked "Carol" whether to give the answer to the meeting
    When "Carol" says "Smith, yes or Smith, no. I am reading."
    Then the answer is given to the asker alone

  Scenario: a seat that joins while an answer is being spoken stops it
    Given the meeting is in a speech venue
    And the smith is speaking an answer to a question of "Carol" to the meeting
    When a seat named "Sam" joins the meeting
    Then the smith stops speaking
    And the smith tells the meeting that the rest of the answer went to the asker alone
    And the answer is given to the asker alone
