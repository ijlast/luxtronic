package github.ijl.luxtronik2;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.time.Duration;
import java.util.Arrays;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;

import github.ijl.luxtronik2.config.ServiceProperties;
import github.ijl.luxtronik2.config.v161.Calculations;
import github.ijl.luxtronik2.config.v161.Parameters;

@Service
@Slf4j
public final class HeatPumpSocketWrapper implements AutoCloseable {
    public static final int BYTES_PER_INT = 4;

    private static final int READ_TIMEOUT_MILLIS = 10_000;
    private static final int CONNECT_TIMEOUT_MILLIS = 10_000;
    private static final int MAX_RESPONSE_VALUES = 4096;
    private static final int FIRST_FIRMWARE_VERSION_INDEX = 81;
    private static final int LAST_FIRMWARE_VERSION_INDEX = 90;
    private static final int MIN_PARAMETER_VALUES = Arrays.stream(Parameters.values()).mapToInt(Parameters::getIntegerValue).max().orElseThrow() + 1;
    private static final int MIN_CALCULATION_VALUES = Arrays.stream(Calculations.values()).mapToInt(Calculations::getIntegerValue).max().orElseThrow() + 1;
    private static final Duration MAX_RECOVERY_DURATION = Duration.ofHours(1);
    private static final long INITIAL_RETRY_DELAY_MILLIS = 1_000;
    private static final long MAX_RETRY_DELAY_MILLIS = Duration.ofMinutes(5).toMillis();

    private final ServiceProperties properties;
    private Socket socket;

    public HeatPumpSocketWrapper(final ServiceProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    protected synchronized void initializeConnection() throws IOException {
        executeWithRecovery(() -> null);
    }

    @PreDestroy
    @Override
    public synchronized void close() throws IOException {
        if (socket != null) {
            log.info("Closing heat pump connection");
            final Socket currentSocket = socket;
            socket = null;
            currentSocket.close();
        }
    }

    /**
     * Sends one protocol command and reads its complete response. Commands are
     * retried from the beginning after a connection or response-integrity failure.
     *
     * @param command
     *            protocol command (3002, 3003 or 3004)
     * @param arguments
     *            command arguments
     * @return returned values for reads, or command and value for a 3002 response
     * @throws IOException
     *             if the operation is interrupted or cannot be completed
     */
    public synchronized ByteBuffer request(final int command, final int... arguments) throws IOException {
        validateRequest(command, arguments);
        return executeWithRecovery(() -> {
            writeRequest(command, arguments);
            return switch (command) {
                case 3002 -> readFixedResponse(command);
                case 3003 -> readVariableResponse(command, false, MIN_PARAMETER_VALUES);
                case 3004 -> readVariableResponse(command, true, MIN_CALCULATION_VALUES);
                default -> throw new IllegalArgumentException("Unsupported Luxtronik command: " + command);
            };
        });
    }

    private void validateRequest(final int command, final int[] arguments) {
        final int expectedArguments = switch (command) {
            case 3002 -> 2;
            case 3003, 3004 -> 1;
            default -> throw new IllegalArgumentException("Unsupported Luxtronik command: " + command);
        };
        if (arguments.length != expectedArguments) {
            throw new IllegalArgumentException("Command " + command + " expects " + expectedArguments + " arguments");
        }
    }

    private <T> T executeWithRecovery(final IOOperation<T> operation) throws IOException {
        final long recoveryStartedAt = System.nanoTime();
        long retryDelayMillis = INITIAL_RETRY_DELAY_MILLIS;
        IOException lastFailure = null;

        while (true) {
            if (lastFailure != null && System.nanoTime() - recoveryStartedAt >= MAX_RECOVERY_DURATION.toNanos()) {
                log.error("Unable to communicate with the heat pump for {}. Exiting for container restart.", MAX_RECOVERY_DURATION, lastFailure);
                System.exit(1);
                throw new IOException("System.exit returned unexpectedly", lastFailure);
            }

            try {
                connectIfNeeded();
                return operation.execute();
            } catch (final IOException e) {
                lastFailure = e;
                discardSocket();
                final long elapsedMillis = Duration.ofNanos(System.nanoTime() - recoveryStartedAt).toMillis();
                final long remainingMillis = MAX_RECOVERY_DURATION.toMillis() - elapsedMillis;
                final long delayMillis = Math.min(retryDelayMillis, Math.max(remainingMillis, 0));
                log.warn("Heat pump communication failed; retrying in {} ms", delayMillis, e);
                sleepBeforeRetry(delayMillis, e);
                retryDelayMillis = Math.min(retryDelayMillis * 2, MAX_RETRY_DELAY_MILLIS);
            }
        }
    }

    private void connectIfNeeded() throws IOException {
        if (socket != null && socket.isConnected() && !socket.isClosed() && !socket.isInputShutdown() && !socket.isOutputShutdown()) {
            return;
        }

        discardSocket();
        final int port = Integer.parseInt(properties.getPort());
        final Socket newSocket = new Socket();
        try {
            newSocket.connect(new InetSocketAddress(properties.getIp(), port), CONNECT_TIMEOUT_MILLIS);
            newSocket.setKeepAlive(true);
            newSocket.setSoTimeout(READ_TIMEOUT_MILLIS);
            socket = newSocket;
            log.info("Connected to heat pump at {}:{}", properties.getIp(), port);
        } catch (final IOException e) {
            try {
                newSocket.close();
            } catch (final IOException closeException) {
                e.addSuppressed(closeException);
            }
            throw e;
        }
    }

    private void writeRequest(final int command, final int... arguments) throws IOException {
        final DataOutputStream output = new DataOutputStream(socket.getOutputStream());
        output.writeInt(command);
        for (final int argument : arguments) {
            output.writeInt(argument);
        }
        output.flush();
    }

    private ByteBuffer readFixedResponse(final int expectedCommand) throws IOException {
        final DataInputStream input = new DataInputStream(socket.getInputStream());
        final int actualCommand = input.readInt();
        if (actualCommand != expectedCommand) {
            throw new IOException("Expected response command " + expectedCommand + " but received " + actualCommand);
        }

        final ByteBuffer response = createBigEndianByteBuffer(2 * BYTES_PER_INT);
        response.putInt(actualCommand);
        response.putInt(input.readInt());
        response.flip();
        return response;
    }

    private ByteBuffer readVariableResponse(final int expectedCommand, final boolean containsStatus, final int minimumValueCount) throws IOException {
        final DataInputStream input = new DataInputStream(socket.getInputStream());
        final int actualCommand = input.readInt();
        if (actualCommand != expectedCommand) {
            throw new IOException("Expected response command " + expectedCommand + " but received " + actualCommand);
        }

        if (containsStatus) {
            log.debug("Read response status: {}", input.readInt());
        }

        final int valueCount = input.readInt();
        if (valueCount < minimumValueCount || valueCount > MAX_RESPONSE_VALUES) {
            throw new IOException("Invalid response value count " + valueCount + " for command " + expectedCommand);
        }

        final ByteBuffer values = createBigEndianByteBuffer(valueCount * BYTES_PER_INT);
        for (int i = 0; i < valueCount; i++) {
            values.putInt(input.readInt());
        }
        values.flip();

        if (expectedCommand == 3004) {
            validateFirmwareVersion(values);
        }
        return values;
    }

    private void validateFirmwareVersion(final ByteBuffer values) throws IOException {
        final StringBuilder version = new StringBuilder();
        for (int index = FIRST_FIRMWARE_VERSION_INDEX; index <= LAST_FIRMWARE_VERSION_INDEX; index++) {
            final int character = values.getInt(index * BYTES_PER_INT);
            if (character == 0) {
                continue;
            }
            if (character < 32 || character > 126) {
                throw new IOException("Invalid firmware version character at calculation index " + index);
            }
            version.append((char) character);
        }
        if (version.isEmpty()) {
            throw new IOException("The calculation response did not contain a firmware version");
        }
        log.debug("Read firmware version: {}", version);
    }

    private void discardSocket() {
        if (socket != null) {
            final Socket currentSocket = socket;
            socket = null;
            try {
                currentSocket.close();
            } catch (final IOException e) {
                log.debug("Error closing failed heat pump connection", e);
            }
        }
    }

    private void sleepBeforeRetry(final long delayMillis, final IOException cause) throws IOException {
        try {
            Thread.sleep(delayMillis);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            final IOException interrupted = new IOException("Interrupted while waiting to reconnect to the heat pump", e);
            interrupted.addSuppressed(cause);
            throw interrupted;
        }
    }

    private ByteBuffer createBigEndianByteBuffer(final int bytes) {
        return ByteBuffer.allocate(bytes).order(ByteOrder.BIG_ENDIAN);
    }

    @FunctionalInterface
    private interface IOOperation<T> {
        T execute() throws IOException;
    }
}
