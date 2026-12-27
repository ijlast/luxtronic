package github.ijl.luxtronik2;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.testng.Assert;
import org.testng.annotations.Test;

import github.ijl.luxtronik2.config.ServiceProperties;
import github.ijl.luxtronik2.format.input.TemperatureDeltaConverter;
import github.ijl.luxtronik2.format.output.TemperatureConverter;

public class HeatPumpSocketWrapperTest {
    @Test
    public void requestReadsCompleteCalculationResponse() throws Exception {
        try (ServerSocket server = new ServerSocket(0); ExecutorService executor = Executors.newSingleThreadExecutor()) {
            final Future<?> serverTask = executor.submit(() -> {
                try (Socket client = server.accept()) {
                    final DataInputStream input = new DataInputStream(client.getInputStream());
                    Assert.assertEquals(input.readInt(), 3004);
                    Assert.assertEquals(input.readInt(), 0);

                    final DataOutputStream output = new DataOutputStream(client.getOutputStream());
                    writeIntFragmented(output, 3004);
                    output.writeInt(0);
                    output.writeInt(183);
                    for (int index = 0; index < 183; index++) {
                        output.writeInt(index == 81 ? '1' : index == 82 ? '.' : index == 83 ? '6' : index == 84 ? '.' : index == 85 ? '1' : 0);
                    }
                    output.flush();
                } catch (final IOException | InterruptedException e) {
                    throw new RuntimeException(e);
                }
            });

            try (HeatPumpSocketWrapper wrapper = new HeatPumpSocketWrapper(propertiesFor(server))) {
                final ByteBuffer values = wrapper.request(3004, 0);
                Assert.assertEquals(values.getInt(81 * HeatPumpSocketWrapper.BYTES_PER_INT), '1');
                Assert.assertEquals(values.getInt(83 * HeatPumpSocketWrapper.BYTES_PER_INT), '6');
            }
            serverTask.get(5, TimeUnit.SECONDS);
        }
    }

    @Test
    public void malformedResponseClosesSocketAndRetriesWholeRequest() throws Exception {
        try (ServerSocket server = new ServerSocket(0); ExecutorService executor = Executors.newSingleThreadExecutor()) {
            final Future<?> serverTask = executor.submit(() -> {
                try (Socket firstClient = server.accept()) {
                    assertRequest(firstClient, 3003, 0);
                    final DataOutputStream output = new DataOutputStream(firstClient.getOutputStream());
                    output.writeInt(3004);
                    output.flush();
                } catch (final IOException e) {
                    throw new RuntimeException(e);
                }

                try (Socket secondClient = server.accept()) {
                    assertRequest(secondClient, 3003, 0);
                    final DataOutputStream output = new DataOutputStream(secondClient.getOutputStream());
                    output.writeInt(3003);
                    output.writeInt(5);
                    for (int index = 0; index < 5; index++) {
                        output.writeInt(index * 10);
                    }
                    output.flush();
                } catch (final IOException e) {
                    throw new RuntimeException(e);
                }
            });

            try (HeatPumpSocketWrapper wrapper = new HeatPumpSocketWrapper(propertiesFor(server))) {
                final ByteBuffer values = wrapper.request(3003, 0);
                Assert.assertEquals(values.remaining(), 5 * HeatPumpSocketWrapper.BYTES_PER_INT);
                Assert.assertEquals(values.getInt(4 * HeatPumpSocketWrapper.BYTES_PER_INT), 40);
            }
            serverTask.get(8, TimeUnit.SECONDS);
        }
    }

    @Test
    public void invalidFirmwareVersionClosesSocketAndRetriesWholeCalculationRead() throws Exception {
        try (ServerSocket server = new ServerSocket(0); ExecutorService executor = Executors.newSingleThreadExecutor()) {
            final Future<?> serverTask = executor.submit(() -> {
                try (Socket firstClient = server.accept()) {
                    assertRequest(firstClient, 3004, 0);
                    writeCalculations(firstClient, false);
                } catch (final IOException e) {
                    throw new RuntimeException(e);
                }

                try (Socket secondClient = server.accept()) {
                    assertRequest(secondClient, 3004, 0);
                    writeCalculations(secondClient, true);
                } catch (final IOException e) {
                    throw new RuntimeException(e);
                }
            });

            try (HeatPumpSocketWrapper wrapper = new HeatPumpSocketWrapper(propertiesFor(server))) {
                final ByteBuffer values = wrapper.request(3004, 0);
                Assert.assertEquals(values.getInt(81 * HeatPumpSocketWrapper.BYTES_PER_INT), '1');
            }
            serverTask.get(8, TimeUnit.SECONDS);
        }
    }

    @Test
    public void writeIsVerifiedByReadingParameterAgain() throws Exception {
        final ServiceProperties properties = new ServiceProperties();
        properties.setMinTemperatureDelta(-5F);
        properties.setMaxTemperatureDelta(5F);
        final HeatPumpSocketWrapper wrapper = mock(HeatPumpSocketWrapper.class);
        when(wrapper.request(3002, 1, 10)).thenReturn(intBuffer(3002, 10));
        when(wrapper.request(3003, 0)).thenReturn(intBuffer(0, 5, 0, 0, 0), intBuffer(0, 10, 0, 0, 0));
        final HeatPumpController controller = new HeatPumpController(List.of(new TemperatureDeltaConverter(properties)), wrapper);

        Assert.assertEquals(controller.heating("TemperatureDelta", "1.0"), "200 OK");
        verify(wrapper).request(3002, 1, 10);
        verify(wrapper, times(2)).request(3003, 0);
    }

    @Test
    public void missingMappedConverterFailsExplicitly() throws IOException {
        final HeatPumpSocketWrapper wrapper = mock(HeatPumpSocketWrapper.class);
        final int[] calculationValues = new int[183];
        when(wrapper.request(3004, 0)).thenReturn(intBuffer(calculationValues));
        final HeatPumpController controller = new HeatPumpController(List.of(), wrapper);

        try {
            controller.calculations();
            Assert.fail("Expected missing converter to fail");
        } catch (final IllegalStateException e) {
            Assert.assertTrue(e.getMessage().contains(TemperatureConverter.class.getName()));
        }
    }

    private static ServiceProperties propertiesFor(final ServerSocket server) {
        final ServiceProperties properties = new ServiceProperties();
        properties.setIp("127.0.0.1");
        properties.setPort(Integer.toString(server.getLocalPort()));
        return properties;
    }

    private static void assertRequest(final Socket client, final int command, final int argument) throws IOException {
        final DataInputStream input = new DataInputStream(client.getInputStream());
        Assert.assertEquals(input.readInt(), command);
        Assert.assertEquals(input.readInt(), argument);
    }

    private static void writeIntFragmented(final DataOutputStream output, final int value) throws IOException, InterruptedException {
        final byte[] bytes = ByteBuffer.allocate(HeatPumpSocketWrapper.BYTES_PER_INT).order(ByteOrder.BIG_ENDIAN).putInt(value).array();
        output.write(bytes, 0, 2);
        output.flush();
        Thread.sleep(20);
        output.write(bytes, 2, 2);
        output.flush();
    }

    private static void writeCalculations(final Socket client, final boolean includeFirmwareVersion) throws IOException {
        final DataOutputStream output = new DataOutputStream(client.getOutputStream());
        output.writeInt(3004);
        output.writeInt(0);
        output.writeInt(183);
        for (int index = 0; index < 183; index++) {
            final int versionCharacter = index == 81 ? '1' : index == 82 ? '.' : index == 83 ? '6' : index == 84 ? '.' : index == 85 ? '1' : 0;
            output.writeInt(includeFirmwareVersion ? versionCharacter : 0);
        }
        output.flush();
    }

    private static ByteBuffer intBuffer(final int... values) {
        final ByteBuffer buffer = ByteBuffer.allocate(values.length * HeatPumpSocketWrapper.BYTES_PER_INT).order(ByteOrder.BIG_ENDIAN);
        for (final int value : values) {
            buffer.putInt(value);
        }
        return buffer.flip();
    }
}
