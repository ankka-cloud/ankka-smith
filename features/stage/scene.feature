Feature: A scene played by staged participants
  The stage plays a written scene in a meeting: staged participants take seats, say their lines on
  their cues, and the scene's expectations are held against what the smith did. A staged
  participant is treated as a person is: it claims its seat the same way and is refused where a
  person would be.

  Background:
    Given an installation with the persons "Carol" and "Dev"
    And a project "shop" with the services "orders" and "stock", both running
    And "Carol" may read the project "shop"
    And "Dev" may not read the project "shop"

  Scenario: the stage plays a scene from its first line to its last
    Given a scene with staged participants that play "Carol" and "Dev"
    When the stage plays the scene
    Then every line of the scene is said from the seat of its staged participant
    And the scene ends as passed
    And the report lists every line, every reply of the smith, every answer with its basis and every expectation with its result

  Scenario: a staged participant claims its seat as a person does
    Given a scene with a staged participant that plays "Carol"
    When the stage plays the scene
    Then the staged participant starts a claim as "Carol"
    And the claim code is said from the seat of the staged participant

  Scenario: a staged participant that plays no person holds an unidentified seat
    Given a scene with a staged participant that plays no person
    When the stage plays the scene
    Then the seat of that staged participant is an unidentified seat

  Scenario Outline: a line is said when its cue happens
    Given a scene with a line whose cue is <cue>
    When the stage plays the scene
    Then the line is said after <cue> and not before

    Examples:
      | cue                                           |
      | the meeting starts                            |
      | the smith finishes a reply                    |
      | the surface of the meeting takes the shape "service" |
      | "5" seconds pass after the line before it     |

  Scenario: a cue may wait for the reply to a named line
    Given a scene whose second line is a question asked before the first line is answered
    And a third line whose cue is the smith finishes its reply to the first line
    When the stage plays the scene
    Then the third line is said after the reply to the first line and not before
    And the report lists each reply with the line it replies to

  Scenario: an expectation that is not met fails the scene
    Given a scene that expects the answer to the first line to name "payroll"
    When the stage plays the scene
    Then the scene ends as failed
    And the report names the line, what was expected and what the smith did

  Scenario: a cue that never happens fails the scene
    Given a scene with a line whose cue is the surface of the meeting takes the shape "service"
    And the smith never moves the surface to the shape "service"
    When the stage plays the scene
    Then the scene ends as failed within the limit of the scene
    And the report names the cue that did not happen

  Scenario: a staged participant is refused where a person would be
    Given a scene in which the staged participant that plays "Dev" asks the smith which services of "shop" are running
    When the stage plays the scene
    Then the smith makes no reading as "Dev"
    And the answer names no service

  Scenario: a scene played twice against a scripted model ends the same way
    Given a scene with staged participants that play "Carol" and "Dev"
    And the smith answers from a scripted model
    When the stage plays the scene twice
    Then both reports hold the same lines, replies and results

  Scenario: the stage plays a scene in a speech venue
    Given a scene with staged participants that play "Carol" and "Dev"
    When the stage plays the scene in a speech venue
    Then every line of the scene is heard from the seat of its staged participant
    And the scene ends as passed

  Scenario: a staged participant claims its seat by speaking its claim code
    Given a scene with a staged participant that plays "Carol"
    When the stage plays the scene in a speech venue
    Then the staged participant starts a claim as "Carol"
    And the claim code is heard from the seat of the staged participant

  Scenario: an expectation of what the smith spoke is held against what the stage heard
    Given a scene that expects the smith to speak "payroll" after the first line
    And the stage hears the smith speak nothing after the first line
    When the stage plays the scene in a speech venue
    Then the scene ends as failed
    And the report names the line, what was expected and what the stage heard

  Scenario: a scene stops the edge and starts another at a cue
    Given a scene that stops the edge and starts another when the smith finishes its reply to the first line
    When the stage plays the scene in a speech venue
    Then the edge is stopped and another is started after the reply to the first line and not before
    And the scene ends as passed

  Scenario: a scene written for a text venue plays in a speech venue
    Given a scene that ends as passed in a text venue
    And the smith answers from a scripted model
    When the stage plays the scene in a speech venue
    Then the scene ends as passed
    And the report holds the same lines, replies and results

  Scenario: the stage checks a speech venue against the interface
    Given a speech venue that keeps every rule of the interface but one
    When the stage checks the speech venue against the interface
    Then the report names that rule as broken
    And the report names every other rule as kept
