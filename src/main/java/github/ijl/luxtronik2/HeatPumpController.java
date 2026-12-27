package github.ijl.luxtronik2;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;

import github.ijl.luxtronik2.config.v161.Calculations;
import github.ijl.luxtronik2.config.v161.EnumConstantsMap;
import github.ijl.luxtronik2.config.v161.Parameters;
import github.ijl.luxtronik2.exception.InvalidParameterException;
import github.ijl.luxtronik2.exception.ParameterRuntimeException;
import github.ijl.luxtronik2.format.FormatConverter;
import github.ijl.luxtronik2.format.OneToOneConverter;
import github.ijl.luxtronik2.param.DomesicHotWaterParameter;
import github.ijl.luxtronik2.param.HeatingParameter;

/**
 * Core standalone REST interface to the heat pump. The original Fibaro HC2
 * panel called this API; it remains useful for diagnostics and as an
 * integration boundary for current and future clients.
 */
@RestController
@RequestMapping("luxtronic")
@Slf4j
public class HeatPumpController {
    private static final int WRITE_VERIFICATION_ATTEMPTS = 3;
    private static final long WRITE_VERIFICATION_DELAY_MILLIS = 1_000;

    private final Map<Class<? extends FormatConverter>, FormatConverter> convertersByType;
    private final HeatPumpSocketWrapper heatPumpSocketWrapper;

    private final Map<Integer, Calculations> calculationsMap = EnumConstantsMap.buildFrom(Calculations.class);
    private final Map<Integer, Parameters> parametersMap = EnumConstantsMap.buildFrom(Parameters.class);

    public HeatPumpController(final List<FormatConverter> converters, final HeatPumpSocketWrapper heatPumpSocketWrapper) {
        convertersByType = converters.stream().collect(Collectors.toUnmodifiableMap(FormatConverter::getClass, Function.identity()));
        this.heatPumpSocketWrapper = heatPumpSocketWrapper;
    }

    /**
     * To read parameters send 3003 0000 (0x00 0x00 0x0b 0xbb 0x00 0x00 0x00 0x00)
     * The Luxtronik responds with the command (4 bytes) and the number of
     * parameters that follow (4 bytes), also formatted big endian.
     *
     * @return
     */
    @GetMapping(path = "/parameters", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, String> parameters() {
        log.debug("/parameters called!");
        return getParameters(3003, 0);
    }

    /**
     * To read parameters send 3003 0000 (0x00 0x00 0x0b 0xbb 0x00 0x00 0x00 0x00)
     * The Luxtronik responds with the command (4 bytes) and the number of
     * parameters that follow (4 bytes), also formatted big endian.
     *
     * @return
     */
    @GetMapping(path = "/parameter/{parameter}", produces = MediaType.APPLICATION_JSON_VALUE)
    public String parameter(final @PathVariable("parameter") String pParameter) {
        log.debug("/parameter/" + pParameter + " called!");
        final Map<String, String> result = getParameters(3003, 0);
        return result.get(pParameter);
    }

    /**
     * To read calculations send 3004 0000. The Luxtronik responds with the command,
     * status, value count and calculation values, formatted big endian.
     *
     * @return
     */
    @GetMapping(path = "/calculations", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, String> calculations() {
        log.debug("/calcuations called!");
        return getParameters(3004, 10);
    }

    /**
     * To read calculations send 3004 0000. The Luxtronik responds with the command,
     * status, value count and calculation values, formatted big endian.
     *
     * @return
     */
    @GetMapping(path = "/calculation/{parameter}", produces = MediaType.APPLICATION_JSON_VALUE)
    public String calculation(final @PathVariable("parameter") String pParameter) {
        log.debug("/calculation/" + pParameter + " called!");
        final Map<String, String> result = getParameters(3004, 10);
        return result.get(pParameter);
    }

    /**
     * Set the heating parameters
     *
     * @param pParameter
     *            one of <quote>MODE</quote> or <quote>TemperatureDelta</quote>
     * @param pValue
     *            on of the <code>OperatingMode</code> enums or a temperature
     *            offset.
     * @return HTTP status
     */
    @PutMapping(path = "/heating/{parameter}", produces = MediaType.TEXT_PLAIN_VALUE)
    public String heating(@PathVariable("parameter") String pParameter, @RequestBody String pValue) {
        log.debug("/heating/" + pParameter + " called with value: " + pValue);
        try {
            final HeatingParameter parameter = HeatingParameter.valueOf(pParameter);
            final Class<? extends FormatConverter> convClass = parameter.getFormatConverterClass();
            return setParameter(parameter, parameter.getIntegerValue(), convClass, pValue);
        } catch (IllegalArgumentException _) {
            throw new InvalidParameterException(pParameter, HeatingParameter.class);
        }
    }

    /**
     * Set the hotwater parameters
     *
     * @param pParameter
     *            one of <quote>MODE</quote> or <quote>TemperatureDelta</quote>
     * @param pValue
     *            on of the <code>OperatingMode</code> enums or a temperature
     *            offset.
     * @return HTTP status
     */
    @PutMapping(path = "/hotwater/{parameter}", produces = MediaType.TEXT_PLAIN_VALUE)
    public String hotwater(@PathVariable("parameter") String pParameter, @RequestBody String pValue) {
        log.debug("/hotwater/" + pParameter + " called with value: " + pValue);
        try {
            final DomesicHotWaterParameter parameter = DomesicHotWaterParameter.valueOf(pParameter);
            final Class<? extends FormatConverter> convClass = parameter.getFormatConverterClass();
            return setParameter(parameter, parameter.getIntegerValue(), convClass, pValue);
        } catch (IllegalArgumentException _) {
            throw new InvalidParameterException(pParameter, DomesicHotWaterParameter.class);
        }
    }

    /**
     * Common code for setting heat pump operating mode or temperature delta
     * parameters. synchronized as there is only one connection to the heatpump in
     * this version!
     */
    private String setParameter(final Enum<?> pParameter, final Integer pEnumValue, final @NonNull Class<? extends FormatConverter> pConverter, final String pValue) {
        log.debug("Parameter: " + pParameter.name());
        log.debug("Converter class: " + pConverter);
        log.debug("value: " + pValue);

        try {
            final FormatConverter converter = converterFor(pConverter);
            final Integer value = converter.convertToHeatPumpFormat(pValue);
            log.debug("Converted value: " + value);

            synchronized (heatPumpSocketWrapper) {
                heatPumpSocketWrapper.request(3002, pEnumValue, value);
                Integer actualValue = null;
                for (int attempt = 1; attempt <= WRITE_VERIFICATION_ATTEMPTS; attempt++) {
                    final ByteBuffer response = heatPumpSocketWrapper.request(3003, 0);
                    actualValue = response.getInt(pEnumValue * HeatPumpSocketWrapper.BYTES_PER_INT);
                    if (actualValue.equals(value)) {
                        return HttpStatus.OK.toString();
                    }
                    log.warn("Write verification attempt {} for {} returned {}, expected {}", attempt, pParameter.name(), actualValue, value);
                    if (attempt < WRITE_VERIFICATION_ATTEMPTS) {
                        Thread.sleep(WRITE_VERIFICATION_DELAY_MILLIS);
                    }
                }
                log.error("Write verification failed for {}: expected {}, read back {}", pParameter.name(), value, actualValue);
                throw new ParameterRuntimeException("Heat pump did not apply parameter " + pParameter.name(),
                        new IllegalStateException("Expected " + value + " but read back " + actualValue));
            }
        } catch (final IOException e) {
            log.error("setParameter: Exception writing or verifying parameter", e);
            throw new ParameterRuntimeException("setParameter: Exception writing or verifying parameter", e);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ParameterRuntimeException("setParameter: Interrupted while verifying parameter", e);
        }
    }

    /**
     * Common code for reading parameters and calculations.synchronized as there is
     * only one connection to the heatpump in this version!
     *
     * @param pCommand
     *            command to send
     * @param pSkip
     *            number of leading integer values to skip when mapping
     *            calculations.
     * @return data read from the server.
     */
    private Map<String, String> getParameters(final int pCommand, final int pSkip) {
        try {
            synchronized (heatPumpSocketWrapper) {
                final ByteBuffer output = heatPumpSocketWrapper.request(pCommand, 0);
                output.position(pSkip * HeatPumpSocketWrapper.BYTES_PER_INT);
                return byteBufferToMap(output, pCommand == 3004);
            }
        } catch (final IOException e) {
            log.error("Exception Reading Parameter", e);
            throw new ParameterRuntimeException("getParameter: Exception Reading Parameter", e);
        }
    }

    private Map<String, String> byteBufferToMap(final ByteBuffer pBuffer, boolean pUseCalculations) {
        final Map<String, String> dataMap = new LinkedHashMap<>();
        for (int i = pBuffer.position(); i < pBuffer.limit(); i += HeatPumpSocketWrapper.BYTES_PER_INT) {
            int index = i / HeatPumpSocketWrapper.BYTES_PER_INT;
            String name = Integer.toString(index);
            Class<? extends FormatConverter> convClass = OneToOneConverter.class;

            // Switch between parameters and calculations
            if (pUseCalculations) {
                final Calculations calc = calculationsMap.get(index);
                if (calc != null) {
                    convClass = calc.getFormatConverterClass();
                    name = calc.name();
                }
            } else {
                final Parameters param = parametersMap.get(index);
                if (param != null) {
                    convClass = param.getFormatConverterClass();
                    name = param.name();
                }
            }

            final FormatConverter conv = converterFor(convClass);
            dataMap.put(name, conv.convertToHumanReadable(pBuffer.getInt()));
        }

        return dataMap;
    }

    private FormatConverter converterFor(final Class<? extends FormatConverter> converterClass) {
        final FormatConverter converter = convertersByType.get(converterClass);
        if (converter == null) {
            throw new IllegalStateException("No converter registered for " + converterClass.getName());
        }
        return converter;
    }
}
