Feature: A person claims a seat
  The venue gives every participant a seat, with a name the venue shows. The name proves nothing.
  A person says a seat is theirs by signing in to the installation and starting a claim; the claim
  is proved when its claim code is said from the seat. From then on what that seat says is said by
  that person, who is present until the seat leaves.

  Background:
    Given an installation with the persons "Carol" and "Dev"
    And a meeting the smith attends, convened by "Carol"
    And the seats named "Carol", "Dev" and "Sam" in the meeting

  Scenario: a claim is proved when its claim code is said from the seat
    Given "Dev" has started a claim in the meeting
    When the claim code of "Dev" is said from the seat named "Dev"
    Then the seat named "Dev" is the seat of "Dev"
    And "Dev" is present
    And no utterance holds the claim code

  Scenario: a claim gives its claim code once its person has given the smith leave
    Given "Dev" has started a claim in the meeting
    When "Dev" gives the smith leave
    Then "Dev" is given the claim code of the claim

  Scenario: a claim gives no claim code without leave from its person
    Given "Dev" has started a claim in the meeting
    When "Carol" gives the smith leave under the claim of "Dev"
    Then "Dev" is given no claim code
    And the claim of "Dev" is refused

  Scenario: the name of a seat proves nothing
    Given nobody has claimed the seat named "Carol"
    When the seat named "Carol" says "Smith, which services are running?"
    Then the smith makes no reading
    And the smith tells the seat how a person claims a seat

  Scenario: the convener claims a seat as anyone does
    Given nobody has claimed the seat named "Carol"
    When the seat named "Carol" ends the meeting
    Then the seat is refused
    And the smith attends the meeting

  Scenario: a claim code works once
    Given "Dev" has started a claim in the meeting
    And the claim code of "Dev" has been said from the seat named "Dev"
    When the claim code of "Dev" is said from the seat named "Sam"
    Then the seat named "Sam" is an unidentified seat

  Scenario: a claim code that is not used in time claims nothing
    Given "Dev" has started a claim in the meeting
    And "5" minutes have passed
    When the claim code of "Dev" is said from the seat named "Dev"
    Then the seat named "Dev" is an unidentified seat
    And the smith tells the seat how a person claims a seat

  Scenario: a seat one person has claimed cannot be claimed by another
    Given the seat named "Dev" is the seat of "Dev"
    And "Carol" has started a claim in the meeting
    When the claim code of "Carol" is said from the seat named "Dev"
    Then the seat named "Dev" is the seat of "Dev"
    And the claim of "Carol" is refused

  Scenario: a person who claims a second seat holds both
    Given the seat named "Dev" is the seat of "Dev"
    And "Dev" has started a claim in the meeting
    When the claim code of "Dev" is said from the seat named "Sam"
    Then the seat named "Sam" is the seat of "Dev"
    And the seat named "Dev" is the seat of "Dev"

  Scenario: a person is no longer present when their last seat leaves
    Given the seat named "Dev" is the seat of "Dev"
    When the seat named "Dev" leaves the meeting
    Then "Dev" is not present
    And the smith makes no reading as "Dev"
    And the smith ends the leave "Dev" gave it

  Scenario: a seat that returns is claimed again
    Given the seat named "Dev" was the seat of "Dev" and has left the meeting
    When a seat named "Dev" joins the meeting
    Then the seat named "Dev" is an unidentified seat

  Scenario: a claim is proved when its claim code is heard from the seat
    Given the meeting is in a speech venue
    And "Dev" has started a claim in the meeting
    When the whole claim code of "Dev" is heard from the seat named "Dev"
    Then the seat named "Dev" is the seat of "Dev"
    And "Dev" is present
    And no utterance holds the claim code
    And the smith tells the meeting that whatever is said from the seat named "Dev" is said by "Dev"

  Scenario: a claim code heard in part claims nothing
    Given the meeting is in a speech venue
    And "Dev" has started a claim in the meeting
    When part of the claim code of "Dev" is heard from the seat named "Dev"
    Then the seat named "Dev" is an unidentified seat
    And the smith tells the seat how a person claims a seat

  Scenario: whatever is said from a claimed seat is said by its person
    Given the meeting is in a speech venue
    And the seat named "Dev" is the seat of "Dev"
    When someone who is not "Dev" says "we should ask about stock" from the seat named "Dev"
    Then that utterance is an utterance of "Dev"
