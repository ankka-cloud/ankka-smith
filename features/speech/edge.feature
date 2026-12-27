Feature: The edge holds nothing
  The edge holds the smith's seat in a speech venue and passes words between the venue and the
  smith: through it the smith hears and speaks. Nothing
  of the meeting is kept there, so it may be stopped while the meeting goes on and another started.
  While the edge is away the smith hears and speaks nothing. When an edge returns the smith takes
  the seats as the venue reports them.

  Background:
    Given an installation with the persons "Carol" and "Dev"
    And a project "shop" with a running service
    And "Carol" and "Dev" may read the project "shop"
    And a meeting in a speech venue the smith attends, convened by "Carol"
    And "Carol" and "Dev" are present

  Scenario: the meeting goes on when the edge is stopped and another is started
    Given the smith answered a question "Dev" asked
    When the edge is stopped and another is started
    Then the smith attends the meeting
    And every seat, claim, utterance and answer of the meeting is kept

  Scenario: the edge holds nothing of the meeting
    Given the smith answered a question "Dev" asked
    When the edge is stopped
    Then the edge holds no utterance, claim code, answer or basis of the meeting

  Scenario: a person whose seat never left is present when the edge returns
    Given the edge is away
    And the speech venue reports that the seat of "Dev" never left the meeting
    When the edge returns
    Then "Dev" is present

  Scenario: a seat that left while the edge was away has left
    Given the edge is away
    And the seat of "Dev" left the meeting while the edge was away
    When the edge returns
    Then "Dev" is not present
    And the smith ends the leave "Dev" gave it

  Scenario: a seat that joined while the edge was away is an unidentified seat
    Given the edge is away
    And a seat named "Sam" joined the meeting while the edge was away
    When the edge returns
    Then the seat named "Sam" is an unidentified seat

  Scenario: a seat the venue cannot say never left is an unidentified seat
    Given the edge is away
    And the speech venue cannot say whether the seat of "Dev" left the meeting
    When the edge returns
    Then the seat named "Dev" is an unidentified seat
    And "Dev" is not present

  Scenario: the smith tells the meeting that it heard nothing while the edge was away
    Given the edge is away
    And "Dev" said "Smith, which services are running?" while the edge was away
    When the edge returns
    Then the smith tells the meeting that it heard nothing while the edge was away
    And no utterance holds the words "Smith, which services are running?"

  Scenario: an answer that was being spoken when the edge stopped is given again
    Given the smith was speaking an answer to the meeting when the edge stopped
    When the edge returns
    Then the answer is spoken to the meeting

  Scenario: an answer that became ready while the edge was away is given when it returns
    Given "Carol" has asked the smith which services of "shop" are running
    And the answer was ready while the edge was away
    And a seat named "Sam" joined the meeting while the edge was away
    When the edge returns
    Then the answer is given to the asker alone
    And the smith tells the meeting that the seat named "Sam" is an unidentified seat

  Scenario: the meeting ends when no edge returns in time
    Given the edge is away
    When "5" minutes pass and no edge returns
    Then the meeting has ended
    And the smith ends the leave "Dev" gave it

  Scenario: another edge takes the seat when the edge stops
    When the edge stops
    Then another edge holds the seat of the smith
    And the smith holds one seat in the speech venue

  Scenario: a second edge holds no seat
    Given the edge holds the seat of the smith
    When a second edge is started
    Then the second edge holds no seat
    And the smith holds one seat in the speech venue
