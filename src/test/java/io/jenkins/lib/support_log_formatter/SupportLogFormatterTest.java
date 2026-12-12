/*
 * The MIT License
 *
 * Copyright (c) 2016, CloudBees, Inc.
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */

package io.jenkins.lib.support_log_formatter;

import static io.jenkins.lib.support_log_formatter.SupportLogFormatter.transformMessage;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalToCompressingWhiteSpace;
import static org.hamcrest.Matchers.is;

import edu.umd.cs.findbugs.annotations.CheckForNull;
import edu.umd.cs.findbugs.annotations.NonNull;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.time.Instant;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import org.junit.jupiter.api.Test;

class SupportLogFormatterTest {

    @Test
    void smokes() {
        assertFormatting("1970-01-01 00:00:00.000+0000 [id=999]\tINFO\tsome.pkg.Catcher#robust: some message\n",
                Level.INFO, "some message", null);
        assertFormatting("""
                        1970-01-01 00:00:00.000+0000 [id=999]    WARNING    some.pkg.Catcher#robust: failed to do stuff
                        PhonyException: oops
                            at some.other.pkg.Thrower.buggy(Thrower.java:123)
                            at some.pkg.Catcher.robust(Catcher.java:456)
                        """,
                Level.WARNING, "failed to do stuff", new PhonyException("oops", null));
        assertFormatting("""
                        1970-01-01 00:00:00.000+0000 [id=999]    WARNING    some.pkg.Catcher#robust
                        PhonyException: oops
                            at some.other.pkg.Thrower.buggy(Thrower.java:123)
                            at some.pkg.Catcher.robust(Catcher.java:456)
                        """,
                Level.WARNING, null, new PhonyException("oops", null));
        assertFormatting("""
                        1970-01-01 00:00:00.000+0000 [id=999]    WARNING    some.pkg.Catcher#robust: failed to do stuff
                        PhonyException2: lol
                            at elsewhere.Classname.deeper(Classname.java:321)
                        Caused: PhonyException: oops
                            at some.other.pkg.Thrower.buggy(Thrower.java:123)
                            at some.pkg.Catcher.robust(Catcher.java:456)
                        """,
                Level.WARNING, "failed to do stuff", new PhonyException("oops", new PhonyException2("lol", null)));
        assertFormatting("1970-01-01 00:00:00.000+0000 [id=999]\tWARNING\tsome.pkg.Catcher#robust: failed to do stuff\n" +
                        "I\n  \u21b3 am\n  \u21b3 fancy\n" +
                        "Caused: PhonyException: oops\n" +
                        "\tat some.other.pkg.Thrower.buggy(Thrower.java:123)\n" +
                        "\tat some.pkg.Catcher.robust(Catcher.java:456)\n",
                Level.WARNING, "failed to do stuff", new PhonyException("oops", new FancyException()));
        assertFormatting("1970-01-01 00:00:00.000+0000 [id=999]\tWARNING\tsome.pkg.Catcher#robust: failed to do stuff\n" +
                        "Also:   I\n\t  \u21b3 am\n\t  \u21b3 fancy\n" +
                        "PhonyException: oops\n" +
                        "\tat some.other.pkg.Thrower.buggy(Thrower.java:123)\n" +
                        "\tat some.pkg.Catcher.robust(Catcher.java:456)\n",
                Level.WARNING, "failed to do stuff", new PhonyException("oops", null, new FancyException()));
    }

    @Test
    void testTransformBasics() {
        assertThat(transformMessage("foo", ""), is("foo"));
        assertThat(transformMessage("foo", "    "), is("foo"));
        assertThat(transformMessage("foo\n", ""), is("foo\n"));
        assertThat(transformMessage("foo\r", ""), is("foo\r"));
        assertThat(transformMessage("foo\r\n", ""), is("foo" + System.lineSeparator()));
        assertThat(transformMessage("foo\nbar", ""), is("foo" + System.lineSeparator() + "  \u21b3 bar"));
        assertThat(transformMessage("foo\nbar", "    "), is("foo" + System.lineSeparator() + "      \u21b3 bar"));
        assertThat(transformMessage("foo\rbar", ""), is("foo" + System.lineSeparator() + "  \u21b3 bar"));
        assertThat(transformMessage("foo\rbar", "    "), is("foo" + System.lineSeparator() + "      \u21b3 bar"));
        assertThat(transformMessage("foo\r\nbar", ""), is("foo" + System.lineSeparator() + "  \u21b3 bar"));
        assertThat(transformMessage("foo\r\nbar", "    "), is("foo" + System.lineSeparator() + "      \u21b3 bar"));
        assertThat(transformMessage("foo\n\rbar", ""), is("foo" + System.lineSeparator() + "  \u21b3 " + System.lineSeparator() + "  \u21b3 bar"));
        assertThat(transformMessage("foo\n\rbar", "    "), is("foo" + System.lineSeparator() + "      \u21b3 " + System.lineSeparator() + "      \u21b3 bar"));
    }

    @Test
    void testNewlinesForSecurity3424() {
        assertFormatting("""
                        1970-01-01 00:00:00.000+0000 [id=999]    WARNING    some.pkg.Catcher#robust: oh no
                          \u21b3 1970-01-01 00:00:00.000+0000 [id=999]    SEVERE    fake.Class#foo: injected
                        Also:   SuppressedException: I
                            \u21b3 am
                            \u21b3 suppressed
                                at suppressions.Suppressor.suppress(Suppressor.java:314)
                        PhonyException2: foo
                          \u21b3
                          \u21b3 bar
                            at elsewhere.Classname.deeper(Classname.java:321)
                        Caused: PhonyException: Where is this?
                          \u21b3     at fake.Class.method(Class.java:111)
                            at some.other.pkg.Thrower.buggy(Thrower.java:123)
                            at some.pkg.Catcher.robust(Catcher.java:456)
                        """,
                Level.WARNING, "oh no\n1970-01-01 00:00:00.000+0000 [id=999]\tSEVERE\tfake.Class#foo: injected",
                new PhonyException("Where is this?\n\tat fake.Class.method(Class.java:111)",
                        new PhonyException2("foo\n\nbar", null,
                                new SuppressedException("I\nam\nsuppressed", null))));
    }

    @Test
    void testFormatExactContinuationIndent() {
        LogRecord lr = new LogRecord(Level.WARNING, "oh no\n1970-01-01 00:00:00.000+0000 [id=999]\tSEVERE\tfake.Class#foo: injected");
        lr.setLongThreadID(999);
        lr.setSourceClassName("some.pkg.Catcher");
        lr.setSourceMethodName("robust");
        lr.setInstant(Instant.ofEpochMilli(0));
        assertThat(
                new SupportLogFormatter().format(lr),
                is("1970-01-01 00:00:00.000+0000 [id=999]\tWARNING\tsome.pkg.Catcher#robust: oh no"
                        + System.lineSeparator()
                        + "  \u21b3 1970-01-01 00:00:00.000+0000 [id=999]\tSEVERE\tfake.Class#foo: injected\n"));
    }

    // TODO test abbreviateClassName

    private static void assertFormatting(@NonNull String expected, @NonNull Level level, @CheckForNull String message, @CheckForNull Throwable throwable) {
        LogRecord lr = new LogRecord(level, message);
        if (throwable != null) {
            lr.setThrown(throwable);
        }
        // unused: lr.setLoggerName("some.pkg.Catcher");
        lr.setLongThreadID(999);
        lr.setSourceClassName("some.pkg.Catcher");
        lr.setSourceMethodName("robust");
        lr.setInstant(Instant.ofEpochMilli(0));
        assertThat(new SupportLogFormatter().format(lr), equalToCompressingWhiteSpace(expected));
    }

    private static class PhonyException extends Throwable {
        @SuppressWarnings("OverridableMethodCallInConstructor")
        PhonyException(String message, Throwable cause, Throwable... suppressed) {
            super(message, cause);
            setStackTrace(new StackTraceElement[] {
                    new StackTraceElement("some.other.pkg.Thrower", "buggy", "Thrower.java", 123),
                    new StackTraceElement("some.pkg.Catcher", "robust", "Catcher.java", 456),
            });
            for (Throwable throwable : suppressed) {
                addSuppressed(throwable);
            }
        }
        @Override
        public String toString() {
            // simplify a bit
            return super.toString().replace(getClass().getName(), getClass().getSimpleName());
        }
    }

    private static class PhonyException2 extends Throwable {
        @SuppressWarnings("OverridableMethodCallInConstructor")
        PhonyException2(String message, Throwable cause, Throwable... suppressed) {
            super(message, cause);
            setStackTrace(new StackTraceElement[] {
                    new StackTraceElement("elsewhere.Classname", "deeper", "Classname.java", 321),
                    new StackTraceElement("some.other.pkg.Thrower", "buggy", "Thrower.java", 123),
                    new StackTraceElement("some.pkg.Catcher", "robust", "Catcher.java", 456),
            });
            for (Throwable throwable : suppressed) {
                addSuppressed(throwable);
            }
        }
        @Override
        public String toString() {
            // simplify a bit
            return super.toString().replace(getClass().getName(), getClass().getSimpleName());
        }
    }

    private static class SuppressedException extends Throwable {
        @SuppressWarnings("OverridableMethodCallInConstructor")
        SuppressedException(String message, Throwable cause, Throwable... suppressed) {
            super(message, cause);
            setStackTrace(new StackTraceElement[] {
                    new StackTraceElement("suppressions.Suppressor", "suppress", "Suppressor.java", 314),
                    new StackTraceElement("some.other.pkg.Thrower", "buggy", "Thrower.java", 123),
                    new StackTraceElement("some.pkg.Catcher", "robust", "Catcher.java", 456),
            });
            for (Throwable throwable : suppressed) {
                addSuppressed(throwable);
            }
        }
        @Override
        public String toString() {
            // simplify a bit
            return super.toString().replace(getClass().getName(), getClass().getSimpleName());
        }
    }

    private static class FancyException extends Throwable {
        FancyException() {
            setStackTrace(new StackTraceElement[] {
                    new StackTraceElement("suppressions.Suppressor", "suppress", "Suppressor.java", 314),
                    new StackTraceElement("some.other.pkg.Thrower", "buggy", "Thrower.java", 123),
                    new StackTraceElement("some.pkg.Catcher", "robust", "Catcher.java", 456),
            });
        }
        @Override
        public void printStackTrace(PrintStream s) {
            s.println("I");
            s.println("am");
            s.println("fancy");
        }

        @Override
        public void printStackTrace(PrintWriter s) {
            s.println("I");
            s.println("am");
            s.println("fancy");
        }
    }
}
