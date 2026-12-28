package com.nightvisual;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Статус «играет в NightMareVisuals» в Discord. Общается только с Discord на этом же компьютере. */
final class DiscordRpc {
	private static final String APP_ID = "1586831495367106693";
	private static volatile Thread thread;

	static void register() {
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK
				.register(client -> set(Config.INSTANCE.discord));
	}

	/** Можно вызывать каждый тик: поток создаётся и останавливается только при смене настройки. */
	static synchronized void set(boolean enabled) {
		if (enabled && thread == null) {
			thread = new Thread(DiscordRpc::run, "nightvisual-discord");
			thread.setDaemon(true);
			thread.start();
		} else if (!enabled && thread != null) {
			thread.interrupt();
			thread = null;
		}
	}

	private static void run() {
		long start = System.currentTimeMillis() / 1000;
		Thread self = Thread.currentThread();
		while (thread == self) {
			try (Pipe pipe = open()) {
				pipe.send(0, "{\"v\":1,\"client_id\":\"" + APP_ID + "\"}");
				pipe.read();
				while (thread == self) {
					pipe.send(1, activity(start));
					pipe.read();
					Thread.sleep(15_000);
				}
				// выключили в меню: убираем статус
				pipe.send(1, "{\"cmd\":\"SET_ACTIVITY\",\"args\":{\"pid\":" + ProcessHandle.current().pid()
						+ "},\"nonce\":\"off\"}");
			} catch (InterruptedException e) {
				return;
			} catch (IOException | RuntimeException e) {
				// Discord не запущен или закрылся: попробуем позже
				try {
					Thread.sleep(15_000);
				} catch (InterruptedException stop) {
					return;
				}
			}
		}
	}

	private static String activity(long start) {
		return "{\"cmd\":\"SET_ACTIVITY\",\"args\":{\"pid\":" + ProcessHandle.current().pid() + ",\"activity\":{"
				+ "\"details\":\"NightMareVisuals\",\"state\":\"Minecraft 1.21.11\","
				+ "\"timestamps\":{\"start\":" + start + "},"
				+ "\"assets\":{\"large_image\":\"logo\",\"large_text\":\"NightMareVisuals\"}}},"
				+ "\"nonce\":\"" + System.nanoTime() + "\"}";
	}

	/** Канал до Discord: именованный канал на Windows, сокет на Linux и macOS. */
	private interface Pipe extends AutoCloseable {
		void write(byte[] data) throws IOException;

		void fill(byte[] data) throws IOException;

		@Override
		void close() throws IOException;

		default void send(int opcode, String json) throws IOException {
			byte[] body = json.getBytes(StandardCharsets.UTF_8);
			ByteBuffer frame = ByteBuffer.allocate(8 + body.length).order(ByteOrder.LITTLE_ENDIAN);
			frame.putInt(opcode).putInt(body.length).put(body);
			write(frame.array());
		}

		default String read() throws IOException {
			byte[] head = new byte[8];
			fill(head);
			ByteBuffer b = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN);
			int opcode = b.getInt(), length = b.getInt();
			if (length < 0 || length > 65_536) throw new IOException("bad frame");
			byte[] body = new byte[length];
			fill(body);
			if (opcode == 2) throw new IOException("closed by Discord");
			return new String(body, StandardCharsets.UTF_8);
		}
	}

	private static Pipe open() throws IOException {
		boolean windows = System.getProperty("os.name").startsWith("Windows");
		String dir = System.getenv("XDG_RUNTIME_DIR");
		if (dir == null) dir = System.getenv("TMPDIR");
		if (dir == null) dir = "/tmp";
		for (int i = 0; i < 10; i++) {
			try {
				if (windows) {
					RandomAccessFile file = new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + i, "rw");
					return new Pipe() {
						public void write(byte[] data) throws IOException {
							file.write(data);
						}

						public void fill(byte[] data) throws IOException {
							file.readFully(data);
						}

						public void close() throws IOException {
							file.close();
						}
					};
				}
				Path path = Path.of(dir, "discord-ipc-" + i);
				if (!Files.exists(path)) continue;
				SocketChannel channel = SocketChannel.open(StandardProtocolFamily.UNIX);
				channel.connect(UnixDomainSocketAddress.of(path));
				return new Pipe() {
					public void write(byte[] data) throws IOException {
						ByteBuffer b = ByteBuffer.wrap(data);
						while (b.hasRemaining()) channel.write(b);
					}

					public void fill(byte[] data) throws IOException {
						ByteBuffer b = ByteBuffer.wrap(data);
						while (b.hasRemaining()) {
							if (channel.read(b) < 0) throw new IOException("end of stream");
						}
					}

					public void close() throws IOException {
						channel.close();
					}
				};
			} catch (IOException e) {
				// этот номер занят или не существует, пробуем следующий
			}
		}
		throw new IOException("Discord not found");
	}
}
