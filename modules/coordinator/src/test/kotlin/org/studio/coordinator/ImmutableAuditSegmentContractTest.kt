package org.studio.coordinator

import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant

fun runImmutableAuditSegmentContractTests() {
    val root = Files.createTempDirectory("studio-immutable-segments")
    try {
        val directory = root.resolve("normal")
        Files.createDirectory(directory)
        val store = ImmutableAuditSegmentStore(directory)
        val first = byteArrayOf(1, 2, 3, 4)
        val second = byteArrayOf(5, 6, 7)
        check(store.append("event-1", first) == 1L)
        check(store.append("event-2", second) == 2L)
        check(store.append("event-1", first) == 1L)
        check(store.readAll().size == 2)
        check(store.readAll()[0].second.contentEquals(first))
        check(store.readAll()[1].second.contentEquals(second))
        check(runCatching { store.append("event-1", second) }.isFailure)
        check(Files.list(directory).use { it.filter { p -> p.fileName.toString().endsWith(".seg") }.count() } == 2L)
        if (Files.getFileStore(directory).supportsFileAttributeView("posix")) {
            val ownerOnly = setOf(
                java.nio.file.attribute.PosixFilePermission.OWNER_READ,
                java.nio.file.attribute.PosixFilePermission.OWNER_WRITE
            )
            val segment = Files.list(directory).use {
                it.filter { p -> p.fileName.toString().endsWith(".seg") }.findFirst().orElseThrow()
            }
            check(Files.getPosixFilePermissions(segment) == ownerOnly)
            check(Files.getPosixFilePermissions(directory.resolve(".segments.lock")) == ownerOnly)
        }

        // Eight independent JVM processes publish distinct segments into one
        // directory. The lock must serialize sequence allocation without forks.
        val crossProcessDirectory = root.resolve("cross-process")
        Files.createDirectory(crossProcessDirectory)
        val javaName = if (System.getProperty("os.name").startsWith("Windows", true)) "java.exe" else "java"
        val javaExecutable = Path.of(System.getProperty("java.home"), "bin", javaName).toString()
        val classPath = System.getProperty("java.class.path")
        val children = (1..8).map { index ->
            ProcessBuilder(
                javaExecutable, "-cp", classPath,
                "org.studio.coordinator.CoordinatorContractTestKt",
                "--segment-child", crossProcessDirectory.toString(), "segment-$index"
            ).redirectErrorStream(true).start()
        }
        val sequences = children.map { process ->
            if (!process.waitFor(30, java.util.concurrent.TimeUnit.SECONDS)) {
                process.destroyForcibly()
                error("Independent segment writer timed out")
            }
            val output = process.inputStream.bufferedReader().readText().trim()
            check(process.exitValue() == 0) { "Independent segment writer failed: $output" }
            output.toLong()
        }.sorted()
        check(sequences == (1L..8L).toList())
        check(ImmutableAuditSegmentStore(crossProcessDirectory).readAll().size == 8)

        // Configured capacity is a hard fail-closed bound; no prior segment is rewritten.
        val boundedDirectory = root.resolve("bounded")
        Files.createDirectory(boundedDirectory)
        val boundedStore = ImmutableAuditSegmentStore(boundedDirectory, maxTotalBytes = 1L)
        check(runCatching { boundedStore.append("capacity-event", first) }.isFailure)
        check(boundedStore.readAll().isEmpty())

        // A fully forced temporary segment is recoverable after interruption
        // before publication. Recovery publishes it and syncs the directory.
        val forcedDirectory = root.resolve("forced")
        Files.createDirectory(forcedDirectory)
        val forcedStore = ImmutableAuditSegmentStore(
            forcedDirectory,
            faultInjector = SegmentFaultInjector { point ->
                if (point == SegmentFaultPoint.AFTER_FILE_FORCE) error("injected interruption")
            }
        )
        check(runCatching { forcedStore.append("forced-event", first) }.isFailure)
        val forcedRecovery = ImmutableAuditSegmentStore(forcedDirectory)
        check(forcedRecovery.readAll().single().second.contentEquals(first))
        check(forcedRecovery.append("forced-event", first) == 1L)

        // Interruption after rename leaves a complete, visible immutable segment.
        val renamedDirectory = root.resolve("renamed")
        Files.createDirectory(renamedDirectory)
        val renamedStore = ImmutableAuditSegmentStore(
            renamedDirectory,
            faultInjector = SegmentFaultInjector { point ->
                if (point == SegmentFaultPoint.AFTER_ATOMIC_RENAME) error("injected interruption")
            }
        )
        check(runCatching { renamedStore.append("renamed-event", second) }.isFailure)
        check(ImmutableAuditSegmentStore(renamedDirectory).readAll().single().second.contentEquals(second))

        // Interruption before a complete temp frame is written is ambiguous and
        // must fail closed. The implementation never deletes the orphan.
        val incompleteDirectory = root.resolve("incomplete")
        Files.createDirectory(incompleteDirectory)
        val incompleteStore = ImmutableAuditSegmentStore(
            incompleteDirectory,
            faultInjector = SegmentFaultInjector { point ->
                if (point == SegmentFaultPoint.AFTER_TEMP_CREATE) error("injected interruption")
            }
        )
        check(runCatching { incompleteStore.append("incomplete-event", first) }.isFailure)
        check(ImmutableAuditSegmentStore(incompleteDirectory).readAll().isEmpty())
        check(Files.list(incompleteDirectory).use { it.anyMatch { p -> p.fileName.toString().startsWith(".orphan-") } })

        // An injected write failure (the deterministic analogue of ENOSPC/EIO)
        // leaves an ambiguous temp file and must not be silently discarded.
        val writeFailureDirectory = root.resolve("write-failure")
        Files.createDirectory(writeFailureDirectory)
        val writeFailureStore = ImmutableAuditSegmentStore(
            writeFailureDirectory,
            faultInjector = SegmentFaultInjector { point ->
                if (point == SegmentFaultPoint.BEFORE_WRITE) throw java.io.IOException("injected ENOSPC")
            }
        )
        check(runCatching { writeFailureStore.append("write-failure-event", first) }.isFailure)
        val afterSpaceRestored = ImmutableAuditSegmentStore(writeFailureDirectory)
        check(afterSpaceRestored.readAll().isEmpty())
        check(Files.list(writeFailureDirectory).use { it.anyMatch { p -> p.fileName.toString().startsWith(".orphan-") } })
        check(afterSpaceRestored.append("write-failure-event", first) == 1L)

        // A directory-sync failure after publication is reported as uncertain;
        // restart can validate the visible segment, but this is not proof that
        // the entry survived a real power loss.
        val syncFailureDirectory = root.resolve("sync-failure")
        Files.createDirectory(syncFailureDirectory)
        val syncCalls = java.util.concurrent.atomic.AtomicInteger()
        val syncFailureStore = ImmutableAuditSegmentStore(
            syncFailureDirectory,
            directorySync = DirectorySync { path ->
                if (syncCalls.incrementAndGet() == 2) error("injected post-rename directory-sync failure")
                FileChannelDirectorySync().sync(path)
            }
        )
        check(runCatching { syncFailureStore.append("sync-failure-event", first) }.isFailure)
        check(ImmutableAuditSegmentStore(syncFailureDirectory).readAll().single().second.contentEquals(first))

        // Complete-frame tampering is detected by the digest chain.
        val tamperDirectory = root.resolve("tamper")
        Files.createDirectory(tamperDirectory)
        ImmutableAuditSegmentStore(tamperDirectory).append("tamper-event", first)
        val segment = Files.list(tamperDirectory).use {
            it.filter { p -> p.fileName.toString().endsWith(".seg") }.findFirst().orElseThrow()
        }
        val bytes = Files.readAllBytes(segment)
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
        Files.write(segment, bytes)
        check(runCatching { ImmutableAuditSegmentStore(tamperDirectory).readAll() }.isFailure)

        // Audit adapter persists only the fixed redacted event vocabulary.
        val auditDirectory = root.resolve("audit")
        Files.createDirectory(auditDirectory)
        val audit = ImmutableSegmentAuditSink(auditDirectory)
        val event = AuditEvent(
            "request-1", "lookup-record", "controlled-external-v1",
            "policy:1.0.0", "STARTED", "AUTHORIZED", Instant.parse("2026-12-29T00:00:00Z")
        )
        check(audit.append(event))
        check(!audit.append(event.copy(requestId = "contains secret")))
        check(Files.list(auditDirectory).use { it.filter { p -> p.fileName.toString().endsWith(".seg") }.count() } == 1L)

        println("immutable audit segment contract tests: PASS")
    } finally {
        root.toFile().deleteRecursively()
    }
}
