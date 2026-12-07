/*-
 * ---license-start
 * keycloak-config-cli
 * ---
 * Copyright (C) 2017 - 2026 keycloak-config-cli contributors
 * ---
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 * ---license-end
 */

package io.github.doriangrelu.keycloak.config.infrastructure.cli.shell;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.nio.charset.StandardCharsets;
import java.util.function.BooleanSupplier;

/**
 * Keys typed only once the prompt is on the screen, as a user does; then nothing more for a while, and the end of input.
 * A stand-in terminal reads its input as soon as it is created: keys given at once would be echoed as typed ahead, a
 * Ctrl+C would be raised before the line reader listens to it, and an end of input right after it would race with it.
 */
final class KeysAfterPrompt extends InputStream {

    /** How long to wait for the prompt, and how long the user stays idle after the keys. */
    private static final long PATIENCE_MILLIS = 5_000;

    private final ByteArrayOutputStream screen;
    private final String prompt;
    private final byte[] keys;
    private int next;

    KeysAfterPrompt(ByteArrayOutputStream screen, String prompt, String keys) {
        this.screen = screen;
        this.prompt = prompt;
        this.keys = keys.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public int read() throws IOException {
        if (!waitFor(() -> this.screen.toString(StandardCharsets.UTF_8).contains(this.prompt))) {
            return -1;
        }
        if (this.next < this.keys.length) {
            return this.keys[this.next++] & 0xFF;
        }
        waitFor(() -> false);
        return -1;
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
        if (length == 0) {
            return 0;
        }
        int first = read();
        if (first < 0) {
            return -1;
        }
        buffer[offset] = (byte) first;
        int count = 1;
        while (count < length && this.next < this.keys.length) {
            buffer[offset + count++] = this.keys[this.next++];
        }
        return count;
    }

    /** Whether the condition came true before the patience ran out. */
    private static boolean waitFor(BooleanSupplier condition) throws InterruptedIOException {
        long end = System.currentTimeMillis() + PATIENCE_MILLIS;
        while (!condition.getAsBoolean()) {
            if (System.currentTimeMillis() > end) {
                return false;
            }
            try {
                Thread.sleep(5);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new InterruptedIOException("closed");
            }
        }
        return true;
    }
}
