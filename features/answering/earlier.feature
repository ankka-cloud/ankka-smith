Feature: What a person who was not present may read
  A person reads what was said and answered to the meeting while they were present. What was given
  to the meeting while they were not present they read only after the convener says yes, and the
  smith tells the meeting so before it asks. An answer given to the asker alone is never theirs to
  read.

  Background:
    Given an installation with the persons "Carol", "Dev" and "Eve"
    And a project "payroll" with a running service
    And "Carol" and "Dev" may read the project "payroll"
    And "Eve" may not read the project "payroll"
    And a meeting the smith attends, convened by "Carol"
    And "Carol" and "Dev" are present

  Scenario: a person reads what was given to the meeting while they were present
    Given the smith gave the meeting an answer about the services of the project "payroll"
    When "Dev" reads the meeting
    Then "Dev" reads the answer

  Scenario: the smith tells the meeting when a person becomes present after an answer was given
    Given the smith gave the meeting an answer about the services of the project "payroll"
    When "Eve" claims a seat in the meeting
    Then the smith tells the meeting that "Eve" was not present for an answer the meeting was given
    And the smith asks "Carol" whether "Eve" may read what the meeting was given while "Eve" was not present

  Scenario: the convener's yes lets a person read what the meeting was given while they were not present
    Given the smith gave the meeting an answer about the services of the project "payroll"
    And "Eve" has claimed a seat in the meeting
    And the smith asked "Carol" whether "Eve" may read what the meeting was given while "Eve" was not present
    When "Carol" says yes
    And "Eve" reads the meeting
    Then "Eve" reads the answer
    And the yes of "Carol" is kept with the meeting

  Scenario: without the convener's yes a person reads only what was given while they were present
    Given the smith gave the meeting an answer about the services of the project "payroll"
    And "Eve" has claimed a seat in the meeting
    And the smith asked "Carol" whether "Eve" may read what the meeting was given while "Eve" was not present
    When "Carol" says no
    And "Eve" reads the meeting
    Then "Eve" reads no answer

  Scenario: only the convener's yes lets a person read what they were not present for
    Given the smith gave the meeting an answer about the services of the project "payroll"
    And "Eve" has claimed a seat in the meeting
    And the smith asked "Carol" whether "Eve" may read what the meeting was given while "Eve" was not present
    When "Dev" says yes
    And "Eve" reads the meeting
    Then "Eve" reads no answer

  Scenario: the convener's yes never reaches an answer given to the asker alone
    Given the smith gave "Carol" an answer to the asker alone
    And "Eve" has claimed a seat in the meeting
    And "Carol" has said yes to "Eve" reading what the meeting was given while "Eve" was not present
    When "Eve" reads the meeting
    Then "Eve" reads no answer

  Scenario: nothing is asked when no answer was given before a person became present
    When "Eve" claims a seat in the meeting
    Then the smith asks "Carol" nothing
