package org.studio.coordinator

import org.studio.commons.types.CommonTypes.Identifier
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermission
import java.nio.file.StandardOpenOption
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

fun runDurableLedgerContractTests() {
    val now = Instant.parse("2026-12-28T06:00:00Z")
    val expiry = now.plusSeconds(120)
    val directory = Files.createTempDirectory("studio-ledger-contract")
    try {
        val replayPath = directory.resolve("replay.log")
        val first = LegacyFileReplayGuard(replayPath, Clock.fixed(now, ZoneOffset.UTC))
        val id = Identifier("request", "durable-req-01")
        check(first.claimOnce(id, expiry))
        check(!LegacyFileReplayGuard(replayPath, Clock.fixed(now, ZoneOffset.UTC)).claimOnce(id, expiry))

        val concurrencyPath = directory.resolve("concurrent-replay.log")
        val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(12)
        try {
            val futures = (1..12).map {
                pool.submit<Boolean> {
                    start.await()
                    LegacyFileReplayGuard(concurrencyPath, Clock.fixed(now, ZoneOffset.UTC))
                        .claimOnce(Identifier("request", "one-winner"), expiry)
                }
            }
            start.countDown()
            val accepted = futures.count { it.get() }
            check(accepted == 1)
        } finally {
            pool.shutdownNow()
        }

        // Exercise recovery at several incomplete-frame boundaries. A valid
        // prefix must survive; only the incomplete final frame may be truncated.
        val recoveryBase = directory.resolve("recovery-base.log")
        val firstRecoveryId = Identifier("request", "recovery-first")
        val secondRecoveryId = Identifier("request", "recovery-second")
        check(LegacyFileReplayGuard(recoveryBase, Clock.fixed(now, ZoneOffset.UTC))
            .claimOnce(firstRecoveryId, expiry))
        val firstFrameBytes = Files.readAllBytes(recoveryBase)
        val completeTwoFrame = directory.resolve("recovery-complete.log")
        check(LegacyFileReplayGuard(completeTwoFrame, Clock.fixed(now, ZoneOffset.UTC))
            .claimOnce(firstRecoveryId, expiry))
        check(LegacyFileReplayGuard(completeTwoFrame, Clock.fixed(now, ZoneOffset.UTC))
            .claimOnce(secondRecoveryId, expiry))
        val fullBytes = Files.readAllBytes(completeTwoFrame)
        val secondFrame = fullBytes.copyOfRange(firstFrameBytes.size, fullBytes.size)
        val cutPoints = listOf(1, 11, 12, 13, 40, secondFrame.size - 1).distinct()
            .filter { it in 1 until secondFrame.size }
        check(cutPoints.size >= 5)
        cutPoints.forEachIndexed { index, cut ->
            val partialPath = directory.resolve("recovery-partial-$index.log")
            Files.write(partialPath, firstFrameBytes + secondFrame.copyOfRange(0, cut))
            val recovered = LegacyFileReplayGuard(partialPath, Clock.fixed(now, ZoneOffset.UTC))
            check(!recovered.claimOnce(firstRecoveryId, expiry))
            check(recovered.claimOnce(secondRecoveryId, expiry))
        }

        // Independent JVM processes contend on one request ID. Exactly one may win.
        val crossProcessPath = directory.resolve("cross-process-replay.log")
        val javaName = if (System.getProperty("os.name").startsWith("Windows", true)) "java.exe" else "java"
        val javaExecutable = Path.of(System.getProperty("java.home"), "bin", javaName).toString()
        val classPath = System.getProperty("java.class.path")
        val children = (1..8).map {
            ProcessBuilder(
                javaExecutable, "-cp", classPath,
                "org.studio.coordinator.CoordinatorContractTestKt",
                "--replay-child", crossProcessPath.toString(), "cross-process-one-winner",
                now.toString(), expiry.toString()
            ).redirectErrorStream(true).start()
        }
        val childResults = children.map { process ->
            if (!process.waitFor(30, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                error("Cross-process ledger contender timed out")
            }
            val output = process.inputStream.bufferedReader().readText().trim()
            check(process.exitValue() == 0) { "Cross-process contender failed: $output" }
            output
        }
        check(childResults.count { it == "CLAIMED" } == 1)
        check(childResults.count { it == "REJECTED" } == 7)

        // POSIX files must be created owner-only, not opened broadly and chmodded later.
        if (Files.getFileStore(directory).supportsFileAttributeView("posix")) {
            val ownerOnly = setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)
            check(Files.getPosixFilePermissions(crossProcessPath) == ownerOnly)
            check(Files.getPosixFilePermissions(
                crossProcessPath.resolveSibling(crossProcessPath.fileName.toString() + ".lock")
            ) == ownerOnly)
        }

        // Final-component symlinks and symlinked parent directories are rejected.
        val symlinkTarget = directory.resolve("symlink-target.log")
        Files.write(symlinkTarget, byteArrayOf(1))
        val symlinkPath = directory.resolve("symlink-ledger.log")
        val symlinkChecks = runCatching {
            Files.createSymbolicLink(symlinkPath, symlinkTarget.fileName)
            runCatching {
                LegacyFileReplayGuard(symlinkPath, Clock.fixed(now, ZoneOffset.UTC))
                    .claimOnce(Identifier("request", "symlink-denied"), expiry)
            }.isFailure
        }
        if (symlinkChecks.isSuccess) check(symlinkChecks.getOrThrow())
        val linkedDirectory = directory.resolve("linked-directory")
        val linkedDirectoryChecks = runCatching {
            Files.createSymbolicLink(linkedDirectory, directory)
            runCatching {
                LegacyFileReplayGuard(linkedDirectory.resolve("ledger.log"))
            }.isFailure
        }
        if (linkedDirectoryChecks.isSuccess) check(linkedDirectoryChecks.getOrThrow())

        val reuseAfterExpiry = LegacyFileReplayGuard(replayPath, Clock.fixed(now.plusSeconds(121), ZoneOffset.UTC))
        check(reuseAfterExpiry.claimOnce(id, now.plusSeconds(300)))

        val corruptPath = directory.resolve("corrupt-replay.log")
        check(LegacyFileReplayGuard(corruptPath, Clock.fixed(now, ZoneOffset.UTC))
            .claimOnce(Identifier("request", "corrupt-me"), expiry))
        FileChannel.open(corruptPath, StandardOpenOption.READ, StandardOpenOption.WRITE).use { channel ->
            val last = ByteBuffer.allocate(1)
            channel.read(last, channel.size() - 1)
            last.flip()
            val value = last.get()
            channel.write(ByteBuffer.wrap(byteArrayOf((value.toInt() xor 0x01).toByte())), channel.size() - 1)
            channel.force(true)
        }
        val corruptRejected = runCatching {
            LegacyFileReplayGuard(corruptPath, Clock.fixed(now, ZoneOffset.UTC))
                .claimOnce(Identifier("request", "must-fail-closed"), expiry)
        }
        check(corruptRejected.isFailure)

        val auditPath = directory.resolve("audit.log")
        val audit = FileAuditSink(auditPath)
        val event = AuditEvent(
            "durable-req-01", "lookup-record", "controlled-external-v1",
            "policy:1.0.0", "STARTED", "AUTHORIZED", now
        )
        check(audit.append(event))
        check(audit.append(event.copy(phase = "DENIED", outcome = "DENIED_AUTHORIZATION")))
        check(audit.append(event.copy(phase = "DENIED", outcome = "DENIED_CAPABILITY")))
        check(Files.size(auditPath) > 0)
        check(!audit.append(event.copy(requestId = "contains secret")))

        runImmutableAuditSegmentContractTests()
        println("durable ledger contract tests: PASS")
    } finally {
        directory.toFile().deleteRecursively()
    }
}
