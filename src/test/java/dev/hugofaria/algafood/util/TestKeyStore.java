package dev.hugofaria.algafood.util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/**
 * Generates a throwaway JWT keystore for the test JVM, so that no keypair has
 * to be committed or provided by the environment.
 */
public final class TestKeyStore {

	public static final String ALIAS = "algafood-test";
	public static final String PASSWORD = "test-only";

	private TestKeyStore() {
	}

	public static Path generate() {
		try {
			Path directory = Files.createTempDirectory("algafood-it-keystore");
			Path keyStore = directory.resolve("test.p12");
			Path output = directory.resolve("keytool.log");
			keyStore.toFile().deleteOnExit();

			Process process = new ProcessBuilder(
					Path.of(System.getProperty("java.home"), "bin", "keytool").toString(),
					"-genkeypair", "-alias", ALIAS, "-keyalg", "RSA", "-keysize", "2048",
					"-storetype", "PKCS12", "-keystore", keyStore.toString(),
					"-storepass", PASSWORD, "-keypass", PASSWORD,
					"-validity", "1", "-dname", "CN=algafood-test")
				.redirectErrorStream(true)
				.redirectOutput(output.toFile())
				.start();

			if (!process.waitFor(60, TimeUnit.SECONDS) || process.exitValue() != 0) {
				throw new IllegalStateException("keytool failed: " + Files.readString(output));
			}

			return keyStore;
		} catch (IOException e) {
			throw new IllegalStateException(e);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		}
	}

}
