# Self-Check Questions & Answers

## 1. What's the difference between String and String?, and why is !! a warning sign?

In Kotlin, `String` and `String?` differ in whether they allow null values.

- **String:** A non-nullable type. A variable declared as String must always contain a valid string value.
- **String?:** A nullable type. It can contain either a string or null.

Kotlin provides null-safety features to prevent unexpected NullPointerExceptions. When working with nullable variables, we must handle the possibility of null using safe calls, the Elvis operator, or explicit null checks.

The `!!` operator forcibly tells Kotlin that a value is not null. If the value is actually null, the application throws a NullPointerException at runtime.

**Why is !! a warning sign?**

It bypasses Kotlin's null-safety mechanism and can cause unexpected application crashes. It is generally better to handle nullable values safely rather than assume they will never be null.

---

## 2. Why doesn't a when over a sealed class need an else branch, and how does that help?

A sealed class represents a restricted set of possible subclasses. Kotlin knows all the permitted subclasses within that sealed hierarchy.

When we use a `when` expression with a sealed class, the compiler checks whether every possible subclass has been handled.

Therefore, we don't need an else branch if all possible cases are covered.

**How does this help?**

It provides compile-time safety. If we introduce a new subclass later, Kotlin can identify existing when expressions that do not handle the new case.

This is especially useful in backend applications for handling different states, such as successful payments, failed payments, pending transactions, or refunds.

---

## 3. What happens to a server if blocking database calls run inside coroutines on its request threads?

Coroutines help applications handle concurrent operations efficiently, but they do not automatically make blocking operations non-blocking.

For example, traditional JDBC database calls are blocking operations. When such a call executes, the underlying thread remains occupied until the database operation finishes, even if the surrounding function is a suspend function.

**What happens when too many requests arrive?**

- Multiple request-processing threads become occupied waiting for database responses.
- Fewer threads remain available to handle new incoming requests.
- Request processing becomes slower, increasing overall latency.
- Under heavy traffic, the server may become unresponsive or experience thread exhaustion.

**How can we prevent this?**

Blocking database operations should be moved to an appropriate dispatcher or thread pool designed for blocking I/O. We should also manage database connection-pool capacity properly.

The important point is that using coroutines does not automatically eliminate the limitations of blocking operations.

---

## 4. Trace POST /wallets/{id}/debit from the moment Ktor receives it to the JSON response, naming each plugin and layer it passes through.

When a client sends a debit request, it passes through multiple stages before the server returns a response.

1. **Request Reception:** Ktor receives the incoming HTTP request and identifies the requested route.
2. **Plugins:** Installed plugins perform their configured responsibilities, such as request logging, call identification, content negotiation, and exception handling through StatusPages.
3. **Routing Layer:** Ktor matches the request with the debit endpoint and extracts the wallet ID from the URL.
4. **Request Validation:** The request body is deserialized into the required data structure and validated to ensure the amount and other fields are valid.
5. **Service Layer:** The route calls the wallet service, which contains the business logic for processing the debit.
6. **Repository Layer:** The service communicates with the repository to interact with the database.
7. **Database Layer:** The repository performs the necessary transaction, checks the wallet balance, and updates the balance if sufficient funds are available.
8. **Response Generation:** The result travels back through the service and route layers. Content Negotiation serializes the response into JSON.
9. **Exception Handling:** If an error occurs, StatusPages converts known exceptions into appropriate HTTP status codes and structured JSON error responses.

This layered architecture separates responsibilities and makes the application easier to maintain, test, and debug.

---

## 5. What's the difference between 401 and 403, and between 400 and 409?

These HTTP status codes represent different types of request failures.

**401 Unauthorized**

This means the request does not contain valid authentication credentials. The user may not be logged in, or their authentication token may be invalid or expired.

**403 Forbidden**

This means the user is authenticated, but does not have permission to perform the requested operation.

**400 Bad Request**

This indicates that the request itself is invalid. For example, the client may send a missing field, incorrect data type, or negative transaction amount.

**409 Conflict**

This indicates that the request conflicts with the current state of a resource. For example, attempting to debit more money than the available balance or reusing an idempotency key with a different request payload.

**In short:**
- 401 – Authentication is missing or invalid.
- 403 – Authentication exists, but permission is insufficient.
- 400 – The request contains invalid data.
- 409 – The request conflicts with the current resource state.

---

## 6. Name five things to test on a new endpoint besides the happy path.

Testing an endpoint should involve more than checking whether a valid request returns the expected response.

Important test cases include:

1. **Invalid Input:** Test missing fields, incorrect data types, empty values, negative amounts, and values outside the allowed range.
2. **Resource Not Found:** Check what happens when a requested wallet, user, or transaction does not exist.
3. **Authentication and Authorization:** Verify that unauthenticated users and users without the required permissions cannot access the endpoint.
4. **Duplicate Requests:** Test whether repeated requests with the same idempotency key accidentally perform the same transaction multiple times.
5. **Boundary Conditions:** Test minimum and maximum allowed values, empty collections, and other edge cases.

We should also verify the HTTP status code, response body, error message, and content type.

The objective is to ensure that the endpoint behaves correctly not only under normal conditions but also when something goes wrong.

---

## 7. A query filters on restaurant_id and status and sorts by created_at. Which index would you try, and how would you prove it helped?

I would initially try a composite B-tree index containing the columns in this order:

**(restaurant_id, status, created_at)**

The reason is that the query first filters records using restaurant_id and status and then sorts the matching records using created_at.

The first two columns are equality filters, while the third column helps with the sorting operation.

A composite index allows PostgreSQL to locate the required records more efficiently instead of scanning a large number of rows and performing unnecessary sorting.

**How would I verify that it helped?**

I would use `EXPLAIN ANALYZE` to examine the query execution plan before and after creating the index.

I would compare:
- Total query execution time.
- Number of rows scanned.
- Whether PostgreSQL uses the newly created index.
- Whether an additional sorting operation is required.

I would test with representative data because an index may not provide significant improvement on a very small table.

I would also consider the additional storage and write overhead introduced by maintaining the index.

---

## 8. Why does renaming a column take more than one deploy?

In production systems, application code and database schemas cannot always be updated simultaneously.

During a rolling deployment, old and new application versions may run at the same time. The old version may expect the original column name, while the new version expects the renamed column.

If we rename the column immediately, the older application version may start failing because it can no longer find the column it expects.

**How do we handle this safely?**

We use a migration strategy called **Expand and Contract**.

1. **Expand:** Add the new column without removing the old one.
2. **Application Update:** Deploy application code that supports the transition and can work with the required schema.
3. **Data Migration:** Copy or backfill the existing data into the new column.
4. **Verification:** Ensure all application instances are using the new column correctly.
5. **Contract:** Remove the old column only after no running application version depends on it.

This approach maintains backward compatibility and prevents downtime during database schema changes.

---

## 9. In cache-aside, why delete the cache key after a write instead of updating it?

Cache-aside is a caching strategy in which the application manages the cache separately from the database.

The database is the primary source of truth, while Redis stores temporary copies of frequently accessed data to improve performance.

When a record is updated, we generally follow this process:

1. Update the record in the database.
2. After the database transaction succeeds, delete the corresponding cache key.
3. When the next read request arrives, the application finds that the cache entry is missing.
4. It retrieves the latest value from the database.
5. The application stores the updated value in Redis for future requests.

**Why delete instead of update?**

Updating both the database and cache introduces additional synchronization complexity. If one update succeeds and the other fails, the cache may contain incorrect or stale information.

Deleting the cache entry is simpler because the next read automatically fetches the latest committed value from the database.

However, cache invalidation still requires careful handling of concurrent requests to avoid stale data being repopulated.

---

## 10. Redis restarts and loses everything. What should break, and what shouldn't?

Redis is commonly used as a cache to improve application performance. It should not be the only place where important business data is stored.

If Redis restarts and loses all its cached entries, the following things may happen:

**What should be affected?**

- Cache hit rate temporarily drops.
- More requests reach the database.
- Read operations may become slower.
- The database may experience increased load while the cache is rebuilt.

**What should not be affected?**

- Wallet balances must remain correct.
- Transaction history must remain available.
- Financial records must not be lost.
- Business operations must continue to maintain their correctness.

PostgreSQL should store all important financial information because it is the primary source of truth.

The application should handle cache misses by fetching data from PostgreSQL and rebuilding Redis entries when required.

The key principle is that losing a cache should affect performance, not the correctness or persistence of business data.

---

## 11. Why are one wallet's events keyed by its wallet ID? What goes wrong with random keys?

Kafka uses message keys to decide which partition should receive a message.

If we use the wallet ID as the message key, all events belonging to the same wallet are generally sent to the same Kafka partition.

Kafka preserves message ordering within a partition. This means events related to a particular wallet can be processed in the order they were written to that partition.

This is important for financial operations because the sequence of transactions matters.

For example, a wallet may have a money deposit followed by a debit. Processing these events in the correct order helps maintain consistent wallet-related processing.

**What happens with random keys?**

Random keys may distribute events belonging to the same wallet across different partitions.

Since Kafka does not guarantee ordering across different partitions, consumers may process those events in an unexpected order.

This can create consistency problems, especially when events depend on previous wallet transactions.

Therefore, using the wallet ID as the message key helps maintain ordering for events belonging to the same wallet.

---

## 12. A consumer processes an event, then crashes before committing its offset. What happens next, and how should it cope?

Kafka keeps track of which messages a consumer has successfully processed using offsets.

If a consumer processes an event but crashes before committing its offset, Kafka may deliver that same event again when the consumer restarts.

This means the same event can be processed more than once.

This behavior is known as **at-least-once delivery**.

**How should the consumer handle it?**

The consumer should be idempotent, meaning processing the same event multiple times should not produce duplicate business effects.

A common approach is to assign every event a unique event ID and maintain a record of processed event IDs.

When an event arrives:
1. Check whether its event ID has already been processed.
2. If it has, skip the duplicate operation.
3. Otherwise, perform the required database operation.
4. Store the processed event ID.

The database operation and recording of the event ID should happen in the same database transaction.

This ensures that if Kafka delivers the event again, the consumer can identify it and avoid repeating the operation.

---

## 13. What is the dual-write problem, and how does a transactional outbox solve it?

The dual-write problem occurs when an application needs to update its database and publish an event to a message broker such as Kafka.

These are two separate operations, and they are not automatically part of the same transaction.

This creates two possible failure situations:

- The database update succeeds, but publishing the Kafka event fails. The database contains the change, but other services never receive the event.
- The Kafka event is published successfully, but the database transaction fails. Other services receive an event about a change that never actually happened.

Both situations can lead to inconsistencies between services.

**How does the Transactional Outbox solve this?**

Instead of publishing the event directly to Kafka, the application writes the event into an outbox table in the same database transaction as the business operation.

The process is:

1. Perform the business database update.
2. Insert the corresponding event into the outbox table.
3. Commit both operations in the same transaction.
4. A separate publisher reads committed outbox events.
5. The publisher sends those events to Kafka.

Tools such as Debezium can monitor database changes and publish outbox events to Kafka.

This ensures that if the business transaction succeeds, the corresponding event is also stored reliably for publication.

The publisher may still deliver an event more than once, so consumers should remain idempotent.

---

## 14. When would you call another service over HTTP instead of reacting to its events?

HTTP communication and event-driven communication serve different purposes in a distributed system.

**Use HTTP when an immediate response is required.**

For example, when one service needs to check whether a user exists or whether a payment request is valid before continuing its operation, it can call the required service through HTTP.

The calling service waits for the response and decides what to do next.

**Use events when asynchronous communication is sufficient.**

For example, after an order is successfully placed, the order service can publish an OrderCreated event. Notification, analytics, and inventory services can independently react to that event without the order service waiting for each one.

**Main differences:**

- HTTP is generally request-response communication.
- Events support asynchronous communication.
- HTTP creates a direct dependency between the caller and the called service.
- Events allow multiple services to react independently.
- HTTP is useful when an immediate result is required.
- Events are useful when other services need to react to something that has already happened.

The choice depends on response requirements, coupling, latency, and consistency requirements.

---

## 15. A client retries a refund with the same Idempotency-Key but a different amount. What should the server do, and why?

An idempotency key is used to ensure that retrying the same request does not perform the same operation multiple times.

This is especially important in financial applications because clients may retry requests due to network failures or timeouts.

When the server receives a request, it stores the idempotency key along with information about the original request and its result.

If the client sends the same key again, the server compares the new request with the original one.

There are two possible situations:

1. **Same key and same request:** The server should return the previously stored result instead of performing the operation again.
2. **Same key but different request:** The server should reject the request with `409 Conflict`.

In the case of a refund with a different amount, the server must not perform another refund.

A common implementation stores a hash of the original request payload along with the idempotency key. The new request is compared against that hash.

This prevents accidental duplicate transactions and misuse of idempotency keys.

---

## 16. Two ₹400 debits hit a ₹500 wallet at the same moment. How do an atomic update, SELECT ... FOR UPDATE, and a version column each stop the overdraw?

This is a database concurrency problem.

The wallet has ₹500, and two requests simultaneously try to debit ₹400.

If both requests independently read the balance before either updates it, both may believe sufficient funds are available. This can lead to an incorrect balance or overdraw.

There are three common approaches to prevent this.

**1. Atomic Update**

The balance check and balance deduction happen together in a single database statement.

The database updates the wallet only if the current balance is greater than or equal to the requested debit amount.

Since the operation is atomic, concurrent requests cannot both successfully deduct ₹400 from the same ₹500 balance.

One request succeeds, and the other finds that only ₹100 remains and fails.

**2. Pessimistic Locking – SELECT FOR UPDATE**

This approach locks the wallet row before checking or modifying its balance.

When the first transaction locks the row, the second transaction must wait until the first transaction completes.

After the first transaction deducts ₹400 and commits, the second transaction obtains the lock and sees the updated balance of ₹100.

It then rejects the second debit.

**3. Optimistic Locking – Version Column**

This approach uses a version number to detect whether another transaction has modified the record.

When a transaction reads the wallet, it also reads its current version number.

During the update, the database checks whether the version is still the same.

If another transaction has already updated the wallet, the version will have changed, and the previous update will affect zero rows.

The application can then reload the latest balance and retry or return a conflict.

**In short:**
- Atomic update: Checks and updates the balance in one operation.
- Pessimistic locking: Locks the row so other transactions must wait.
- Optimistic locking: Detects concurrent modifications using a version number.

All three approaches help protect shared financial data from concurrency issues.

---

## 17. Why doesn't a Kotlin Mutex solve that problem in production?

A Kotlin Mutex is used to coordinate access to shared resources between coroutines.

It ensures that only one coroutine at a time can access a particular protected section of code within the scope of that mutex.

However, a Mutex is an in-memory synchronization mechanism.

In production, an application may run across multiple processes or multiple server instances called pods.

Each instance has its own memory and its own Mutex. A Mutex in one instance cannot coordinate access with another instance.

For example, if two debit requests reach two different application instances, both may acquire their own local Mutex and proceed simultaneously.

Therefore, a Kotlin Mutex alone cannot protect shared database records across multiple application instances.

**What should be used instead?**

We should use database-level concurrency controls such as atomic updates, row-level locks, or optimistic locking with version columns.

These mechanisms protect shared data regardless of which application instance processes the request.

---

## 18. Why do we store time in UTC and money as BigDecimal?

We use UTC for timestamps and BigDecimal for monetary values because both help maintain consistency and accuracy.

**Why UTC for time?**

Different services, servers, and users may operate in different time zones.

If every system stores time using its local time zone, comparing timestamps and maintaining event order can become complicated.

UTC provides a common standard for storing timestamps across the entire system.

When displaying the time to a user, the application can convert the UTC timestamp into their local time zone, such as IST.

In PostgreSQL, `TIMESTAMPTZ` is commonly used to store timestamps representing actual points in time.

**Why BigDecimal for money?**

Floating-point types such as Double cannot represent every decimal value precisely because they use binary floating-point representation.

This can introduce small rounding errors during calculations.

Such errors are unacceptable in financial applications because even small inaccuracies can affect transaction amounts and wallet balances.

BigDecimal provides precise decimal arithmetic and allows us to control rounding when required.

PostgreSQL also provides the NUMERIC type for storing exact decimal values.

Therefore:
- UTC ensures consistent time handling.
- BigDecimal ensures accurate monetary calculations.

---

## 19. What separates a WARN log from an ERROR log in our services?

WARN and ERROR are two different logging levels used to communicate the seriousness of an event.

**WARN (Warning)**

A warning represents an unusual or potentially problematic situation that the application has handled successfully.

It does not necessarily mean the application has failed.

For example:
- A user attempts a debit with insufficient funds.
- An API receives an unusually high number of requests.
- A retry is required because a temporary operation failed.

These situations may deserve attention but do not always indicate a system failure.

**ERROR**

An error represents a failure where an operation could not be completed successfully or an unexpected problem occurred.

For example:
- A database connection fails during a required transaction.
- An unexpected exception prevents a request from completing.
- A critical background worker crashes.

**Why is the distinction important?**

It helps developers and operations teams understand the health of the application.

WARN logs help identify unusual situations, while ERROR logs highlight failures that may require immediate investigation.

Logs should include useful information such as request IDs and operation details, but must never expose sensitive information such as passwords, authentication tokens, or unnecessary personal data.

---

## 20. Why must a change to an API or event contract be additive?

In a distributed system, multiple services and clients may use the same API or consume the same events.

These services are not necessarily updated at the same time. One service may already be running a new version while another still uses an older version.

If we suddenly rename or remove an existing field, older consumers may stop working because they still depend on the original field.

This can break communication between services.

**What is an additive change?**

An additive change means introducing new functionality or fields without breaking existing behavior.

For example, adding a new optional field to an API response is generally backward-compatible because older clients can simply ignore it.

However, removing an existing field, changing its meaning, or renaming it can break older consumers.

**How should contract changes be handled?**

- Add new fields as optional whenever possible.
- Avoid immediately removing or renaming existing fields.
- Give consumers time to migrate to the new contract.
- Maintain compatibility between old and new application versions during deployment.
- Remove old fields only after confirming that no active consumers depend on them.

This approach is called backward-compatible or additive API evolution.

It is especially important in microservices because different services may be maintained and deployed independently.
