Feature: The surface of the meeting shows what is being talked about
  A meeting has one surface. The smith steers it as it answers, so that whatever renders the
  surface shows what the answer is about. The surface follows the rule for what the meeting may
  hear: an answer given to the asker alone leaves it as it was.

  Background:
    Given an installation with the person "Carol"
    And a project "shop" with the services "orders" and "stock", both running
    And "Carol" may read the project "shop"
    And a meeting the smith attends, convened by "Carol"
    And "Carol" is present

  Scenario: the surface of a meeting starts at the shape "presence"
    Then the surface of the meeting has the shape "presence"

  Scenario Outline: an answer given to the meeting moves the surface to what it is about
    When the smith gives the meeting an answer about <subject>
    Then the surface of the meeting has the shape <shape> about <about>

    Examples:
      | subject                              | shape     | about                 |
      | the services of the project "shop"   | "estate"  | the project "shop"    |
      | the service "orders"                 | "service" | the service "orders"  |
      | what the service "orders" holds      | "answer"  | the answer            |

  Scenario: an answer given to the asker alone leaves the surface as it was
    Given the surface of the meeting has the shape "estate" about the project "shop"
    When the smith gives "Carol" an answer to the asker alone
    Then the surface of the meeting has the shape "estate" about the project "shop"

  Scenario: the asker reads an answer given to them alone on a surface of their own
    When the smith gives "Carol" an answer to the asker alone
    Then the surface of "Carol" has the shape "answer" about the answer

  Scenario: only the smith steers the surface of a meeting
    When "Carol" steers the surface of the meeting to the shape "service" about the service "stock"
    Then "Carol" is refused
    And the surface of the meeting has the shape "presence"

  Scenario: the surface returns to "presence" when the meeting ends
    Given the surface of the meeting has the shape "estate" about the project "shop"
    When "Carol" ends the meeting
    Then the surface of the meeting has the shape "presence"
