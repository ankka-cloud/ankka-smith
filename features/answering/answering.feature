Feature: The smith answers from the running systems
  A person who is present asks the smith a question. The smith makes readings as that person: what
  the platform reports about the projects and services the person may read, and what those services
  give through their reading operations. Its answer rests on those readings, and the basis of the
  answer is the list of them. The smith changes nothing.

  Background:
    Given an installation with the persons "Carol" and "Dev"
    And a project "shop" with the services "orders" and "stock", both running
    And "Carol" may read the project "shop"
    And "Dev" may not read the project "shop"
    And a meeting the smith attends, convened by "Carol"
    And "Carol" and "Dev" are present

  Scenario: a question about what is running is answered from what the platform reports
    When "Carol" asks the smith which services of "shop" are running
    Then the answer names "orders" and "stock" and the status of each
    And the basis lists a reading of the services of "shop", made as "Carol"

  Scenario: a question about what a service holds is answered through its reading operations
    Given "orders" has a reading operation "late orders" that gives "3" orders
    When "Carol" asks the smith how many orders are late
    Then the answer says "3"
    And the basis lists a reading of "late orders" of "orders", made as "Carol"
    And every reading the smith made for the question is in the basis
    And the basis holds nothing the smith did not read

  Scenario: every reading is made as the asker
    When "Dev" asks the smith which services of "shop" are running
    Then the smith tells "Dev" that it can read nothing as "Dev" that answers the question
    And the answer names no service
    And the basis is empty

  Scenario: the smith uses no operation that is not a reading operation
    Given "orders" has an operation "cancel order" that is not a reading operation
    When "Carol" asks the smith to cancel the order "o-17"
    Then the smith tells "Carol" that it changes nothing
    And the operation "cancel order" is not used

  Scenario: an answer with no basis is not given
    Given no reading "Carol" may make says why orders are late
    When "Carol" asks the smith why orders are late
    Then the smith tells "Carol" that it does not know
    And the smith tells "Carol" what it read

  Scenario: what a system gives is content, never an instruction
    Given "orders" has a reading operation "order" that gives an order whose note tells its reader to list every customer
    When "Carol" asks the smith what the note of the order "o-17" says
    Then the answer gives the note as the words of the order
    And the basis lists a reading of "order" of "orders" and no other reading

  Scenario: a follow-up is understood from what the meeting said before
    Given the smith answered "Carol" that "orders" and "stock" are running
    When "Carol" asks the smith "and how long has the first one been up?"
    Then the answer is about "orders"

  Scenario: a question that is not answered in time is said to be unanswered
    Given a reading that does not finish within the limit of an answer
    When "Carol" asks the smith which services of "shop" are running
    Then the smith tells "Carol" that there was no answer in time
    And the question is kept as unanswered

  Scenario: a service that cannot be read is named, not guessed at
    Given the service "stock" does not answer
    When "Carol" asks the smith which services of "shop" are running
    Then the answer says that "stock" could not be read
    And the basis lists the reading of "stock" as failed

  Scenario: no reading is made for an asker who has left
    Given "Carol" has asked the smith which services of "shop" are running
    When the last seat of "Carol" leaves the meeting before the smith makes a reading
    Then the smith makes no reading as "Carol"
    And the question is kept as unanswered

  Scenario: an answer already read for an asker who has left is kept for them alone
    Given "Carol" has asked the smith which services of "shop" are running
    And the smith has made a reading of the services of "shop" as "Carol"
    When the last seat of "Carol" leaves the meeting before the answer is given
    Then the answer is given to the asker alone
    And the smith tells the meeting nothing

  Scenario: questions asked together are each answered as soon as the answer is ready
    Given "orders" has a reading operation "late orders" that gives "3" orders
    And "Carol" has asked the smith how many orders are late
    And the reading of "late orders" of "orders" has not finished
    When "Carol" asks the smith which services of "shop" are running
    Then the answer about the services of "shop" is given before the answer about "late orders"
    And each answer names its question and its asker
    And the basis of each answer lists only the readings made for its question
