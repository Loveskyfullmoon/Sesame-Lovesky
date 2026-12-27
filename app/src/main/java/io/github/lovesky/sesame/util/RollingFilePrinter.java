package io.github.lovesky.sesame.util;

import com.elvishew.xlog.flattener.Flattener2;
import com.elvishew.xlog.flattener.PatternFlattener;
import com.elvishew.xlog.printer.Printer;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 按条数滚动覆盖的日志文件打印机。
 *
 * <p>替代 XLog 的 FilePrinter：每个按天的日志文件（{@code <baseName>.yyyy-MM-dd.log}）
 * 最多只保留 {@code maxEntries} 条日志（一次 {@code println} 调用算一条，堆栈等续行跟随所属条目）。
 * 写满后丢弃最早的记录，滚动保留最近的日志，避免日志文件无限增长。
 *
 * <p>实现要点：
 * <ul>
 *   <li>后台单线程落盘，并把短时间内的突发日志合并成一批，减少文件读写次数；</li>
 *   <li>未超上限时只在文件末尾追加；超上限时一次性回收到上限的 95%（500→475、1000→950），
 *       随后继续追加，文件始终不超过上限，又不必每条日志都重写整份文件；</li>
 *   <li>裁剪时先写临时文件再原子替换，查看器不会读到写了一半的内容；</li>
 *   <li>同一日志文件可能被宿主多个进程写入：用同目录隐藏的 {@code .<baseName>.lock}
 *       做跨进程文件锁，并通过长度/修改时间校验进程内缓存，避免相互覆盖。</li>
 * </ul>
 */
public final class RollingFilePrinter implements Printer {

    /** 后台合并写入的等待窗口：把这段窗口内的日志一次落盘 */
    private static final long COALESCE_MS = 100L;
    /** 超过该大小的文件一定已超出条数上限，首次裁剪直接读尾部，避免把几十 MB 旧日志整个读进内存 */
    private static final long LARGE_FILE_BYTES = 2L * 1024 * 1024;
    /** 读文件尾部时首次读取的字节数，不够再翻倍 */
    private static final int TAIL_INITIAL_BYTES = 256 * 1024;
    /** 日志条目起始行：HH:mm:ss.SSS 后跟空白 */
    private static final Pattern ENTRY_START = Pattern.compile("^\\d{2}:\\d{2}:\\d{2}\\.\\d{3}\\s");

    private final File folder;
    private final String baseName;
    private final int maxEntries;
    /** 超出上限时回收到该条数（略低于上限），在追加若干条后才会再次裁剪 */
    private final int trimTarget;
    private final Flattener2 flattener;
    private final SimpleDateFormat dayFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());

    private final Object queueLock = new Object();
    private final ArrayDeque<LogItem> queue = new ArrayDeque<>();
    private boolean workerStarted;

    /** 仅后台线程访问的文件状态缓存 */
    private FileState state;

    public RollingFilePrinter(String folderPath, String baseName, int maxEntries, String pattern) {
        this.folder = new File(folderPath);
        this.baseName = baseName;
        this.maxEntries = Math.max(1, maxEntries);
        int reserve = Math.max(1, this.maxEntries / 20);
        this.trimTarget = Math.max(1, this.maxEntries - reserve);
        this.flattener = new PatternFlattener(pattern);
    }

    @Override
    public void println(int logLevel, String tag, String msg) {
        LogItem item = new LogItem(
                System.currentTimeMillis(),
                logLevel,
                tag == null ? "" : tag,
                msg == null ? "" : msg);
        synchronized (queueLock) {
            // 积压超过上限时丢弃最早的：反正落盘后也会被滚掉
            while (queue.size() >= maxEntries) {
                queue.removeFirst();
            }
            queue.addLast(item);
            if (!workerStarted) {
                workerStarted = true;
                Thread worker = new Thread(this::workerLoop, "sesame-log-" + baseName);
                worker.setDaemon(true);
                worker.start();
            }
            queueLock.notifyAll();
        }
    }

    private void workerLoop() {
        while (true) {
            synchronized (queueLock) {
                while (queue.isEmpty()) {
                    try {
                        queueLock.wait();
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            }
            try {
                Thread.sleep(COALESCE_MS);
            } catch (InterruptedException ignored) {
                // 继续处理已入队的日志
            }
            List<LogItem> batch;
            synchronized (queueLock) {
                batch = new ArrayList<>(queue);
                queue.clear();
            }
            if (batch.isEmpty()) {
                continue;
            }
            try {
                writeBatch(batch);
            } catch (Throwable ignored) {
                // 日志写入失败不能影响业务流程
            }
        }
    }

    private void writeBatch(List<LogItem> batch) {
        Map<String, List<String>> grouped = new LinkedHashMap<>();
        for (LogItem item : batch) {
            String line;
            try {
                CharSequence flattened = flattener.flatten(item.timeMillis, item.level, item.tag, item.msg);
                line = flattened == null ? item.msg : flattened.toString();
            } catch (Throwable t) {
                line = item.msg;
            }
            String fileName = baseName + "." + dayFormat.format(new Date(item.timeMillis)) + ".log";
            List<String> entries = grouped.get(fileName);
            if (entries == null) {
                entries = new ArrayList<>();
                grouped.put(fileName, entries);
            }
            entries.add(line);
        }
        for (Map.Entry<String, List<String>> entry : grouped.entrySet()) {
            try {
                writeEntries(new File(folder, entry.getKey()), entry.getValue());
            } catch (Throwable ignored) {
                // 单份文件写入失败不影响其它日志文件
            }
        }
    }

    private void writeEntries(File target, List<String> newEntries) throws IOException {
        File parent = target.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        if (!folder.exists()) {
            folder.mkdirs();
        }
        File lockFile = new File(folder, "." + baseName + ".lock");
        RandomAccessFile lockRaf = null;
        FileChannel lockChannel = null;
        FileLock lock = null;
        try {
            try {
                lockRaf = new RandomAccessFile(lockFile, "rw");
                lockChannel = lockRaf.getChannel();
                lock = lockChannel.lock();
            } catch (Throwable ignored) {
                // 某些外部存储文件系统不支持文件锁：退化为不加锁写入，不能因此丢掉日志
                lock = null;
            }
            writeEntriesLocked(target, newEntries);
        } finally {
            if (lock != null) {
                try {
                    lock.release();
                } catch (Throwable ignored) {
                }
            }
            if (lockChannel != null) {
                try {
                    lockChannel.close();
                } catch (Throwable ignored) {
                }
            }
            if (lockRaf != null) {
                try {
                    lockRaf.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private void writeEntriesLocked(File target, List<String> newEntries) throws IOException {
        long length = target.exists() ? target.length() : 0L;
        long lastModified = target.exists() ? target.lastModified() : 0L;
        String name = target.getName();
        FileState cached = state;
        boolean cacheValid = cached != null
                && cached.name.equals(name)
                && cached.length == length
                && cached.lastModified == lastModified;

        boolean needTrim;
        int existingCount = 0;
        if (length <= 0L) {
            needTrim = false;
        } else if (length > LARGE_FILE_BYTES) {
            needTrim = true;
        } else {
            existingCount = cacheValid ? cached.count : countEntries(target);
            needTrim = existingCount + newEntries.size() > maxEntries;
        }

        if (!needTrim) {
            appendEntries(target, newEntries);
            state = new FileState(name, target.length(), target.lastModified(),
                    existingCount + newEntries.size());
            return;
        }

        List<String> kept = new ArrayList<>();
        int needExisting = trimTarget - newEntries.size();
        if (length > 0L && needExisting > 0) {
            kept.addAll(readLastEntries(target, needExisting));
        }
        kept.addAll(newEntries);
        if (kept.size() > trimTarget) {
            kept = new ArrayList<>(kept.subList(kept.size() - trimTarget, kept.size()));
        }
        writeAtomically(target, kept);
        state = new FileState(name, target.length(), target.lastModified(), kept.size());
    }

    private static void appendEntries(File target, List<String> entries) throws IOException {
        StringBuilder sb = new StringBuilder();
        for (String entry : entries) {
            sb.append(entry).append('\n');
        }
        try (FileOutputStream out = new FileOutputStream(target, true)) {
            out.write(sb.toString().getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void writeAtomically(File target, List<String> entries) throws IOException {
        StringBuilder sb = new StringBuilder();
        for (String entry : entries) {
            sb.append(entry).append('\n');
        }
        byte[] data = sb.toString().getBytes(StandardCharsets.UTF_8);
        File parent = target.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        File tmp = new File(parent, "." + target.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(data);
        }
        try {
            Files.move(tmp.toPath(), target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (Throwable t) {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static int countEntries(File file) {
        try {
            byte[] bytes = Files.readAllBytes(file.toPath());
            return parseEntries(new String(bytes, StandardCharsets.UTF_8), false).size();
        } catch (Throwable t) {
            return 0;
        }
    }

    /** 从文件尾部读取最近的 need 条完整日志；文件大于窗口时逐步扩大读取范围 */
    private static List<String> readLastEntries(File file, int need) {
        if (need <= 0) {
            return new ArrayList<>();
        }
        long length = file.length();
        if (length <= 0L) {
            return new ArrayList<>();
        }
        long chunk = Math.min(length, TAIL_INITIAL_BYTES);
        while (true) {
            long start = Math.max(0L, length - chunk);
            byte[] bytes = new byte[(int) (length - start)];
            try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
                raf.seek(start);
                raf.readFully(bytes);
            } catch (Throwable t) {
                return new ArrayList<>();
            }
            String text = new String(bytes, StandardCharsets.UTF_8);
            List<String> entries = parseEntries(text, start > 0L);
            if (entries.size() >= need || start == 0L) {
                if (entries.size() > need) {
                    return new ArrayList<>(entries.subList(entries.size() - need, entries.size()));
                }
                return entries;
            }
            chunk = Math.min(length, chunk * 2);
        }
    }

    /**
     * 按「HH:mm:ss.SSS 开头的行」把文本切成日志条目；没有时间戳的行算上一条的续行（堆栈等）。
     *
     * @param dropPartialHead 读取的是文件中段时置 true，丢掉开头属于被截断前一条的续行残片
     */
    private static List<String> parseEntries(String text, boolean dropPartialHead) {
        List<String> entries = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            return entries;
        }
        int start = 0;
        int len = text.length();
        StringBuilder current = null;
        while (start < len) {
            int nl = text.indexOf('\n', start);
            int end = nl < 0 ? len : nl;
            String line = text.substring(start, end);
            if (line.endsWith("\r")) {
                line = line.substring(0, line.length() - 1);
            }
            if (ENTRY_START.matcher(line).find()) {
                if (current != null) {
                    entries.add(current.toString());
                }
                current = new StringBuilder(line);
            } else if (current == null) {
                if (!dropPartialHead && !line.isEmpty()) {
                    current = new StringBuilder(line);
                }
            } else {
                current.append('\n').append(line);
            }
            if (nl < 0) {
                break;
            }
            start = nl + 1;
        }
        if (current != null) {
            entries.add(current.toString());
        }
        return entries;
    }

    private static final class LogItem {
        final long timeMillis;
        final int level;
        final String tag;
        final String msg;

        LogItem(long timeMillis, int level, String tag, String msg) {
            this.timeMillis = timeMillis;
            this.level = level;
            this.tag = tag;
            this.msg = msg;
        }
    }

    private static final class FileState {
        final String name;
        final long length;
        final long lastModified;
        final int count;

        FileState(String name, long length, long lastModified, int count) {
            this.name = name;
            this.length = length;
            this.lastModified = lastModified;
            this.count = count;
        }
    }
}
