# High-Performance Java Video Streamer

<img src="./pic.png" width="500" />

A lightweight, high-performance HTTP video streaming server built using **Modern Java (JDK 25)**. This project utilizes **Structured Concurrency** for thread management and **Zero-Copy memory mapping** for efficient data transfer.

## 🚀 Features

* **Structured Concurrency**: Uses `StructuredTaskScope` to manage request-handling threads
safely and efficiently

* **HTTP Range Requests (Partial Content)**: Implements `HTTP 206 Partial Content`
and `bytes range` parsing, enabling seamless video seeking/scrubbing in modern browsers

* **Zero-Copy Streaming**: Utilizes `FileChannel.map` (Memory Mapped I/O) to 
project file regions directly into memory, 
bypassing the Java heap to maximize throughput and minimize GC overhead

* **Virtual Thread Compatibility**: Architected to scale effortlessly 
using Project Loom’s lightweight concurrency model

---

## 🛠️ Advanced Java Implementation (JDK 21/25)

This project serves as a showcase of my deep understanding of the evolving Java ecosystem:

### 1. Structured Concurrency

Instead of traditional `ExecutorService` , I used `StructuredTaskScope` from Project Loom. 
This ensures that if a parent task fails, all child forks (client connections) are properly
closed, preventing thread leaks and improving observability

### 2. Implicit Classes & Simple Main

Leveraging JEP 445/463, the entry point is streamlined using implicitly
declared classes

### 3. Memory Mapped I/O (MMIO) and Zero Copy

By utilizing the Foreign Function & Memory API and
mapping the video file directly into memory,the server achieves near-native performance
the OS handles the paging. Data is transferred from the OS page cache directly to the network socket,
This bypasses the need to load massive files into the Java Heap, 
significantly reducing GC pressure and latency

---

## 🔧 Bug Fix: The "Buffering"

During development, the video stream suffered from frequent buffering. Through debugging, I identified the bottleneck in the `streamRange` method.

### The Problem

Initially, the code attempted to access the backing array of a `MappedByteBuffer`:

```java
// causes slow copies
var slice = segment.slice((int) pos, (int) chuck);
var buf = ByteBuffer.wrap(slice.array());
```

Because `FileChannel.map` creates a **Direct Buffer**, it does not reside on the Java Heap and has no `.array()`. This caused the stream to hang or fail.

### Fix 1: Direct Channel Write

I refactored the utility to write the `MappedByteBuffer` directly to the `SocketChannel`. This allowed the data to move from the OS Page Cache directly to the Socket buffer—true Zero-Copy behavior.

```java
public static void streamRange(Path file, long offset, long len, SocketChannel channel) {
    try (var fc = FileChannel.open(file, StandardOpenOption.READ)) {
        var segment = fc.map(FileChannel.MapMode.READ_ONLY, offset, len);
        while (segment.hasRemaining()) {
            channel.write(segment); // Direct transfer
        }
    } catch (IOException e) {
        throw new RuntimeException(e);
    }
}
```

### Solution: Throttling with Yield

Implemented a `Thread.yield()` mechanism to handle network backpressure gracefully, 
preventing the server from spinning and wasting CPU cycles when 
the network buffer is full.

```java
public static void streamRange(Path file, long offset, long len, SocketChannel channel) {
    try (var fc = FileChannel.open(file, StandardOpenOption.READ)) {
        var segment = fc.map(FileChannel.MapMode.READ_ONLY, offset, len);

        while (segment.hasRemaining()) {
            int written = channel.write(segment);
            
            // Handle network backpressure to maintain high concurrency
            if (written == 0) {
                Thread.yield(); 
            }
        }
    } catch (IOException e) {
        IO.println("Streaming error: " + e.getMessage());
    }
}
```

## How to Get to Work

- change the path in config to where your video files are file local
  (Must add a default source to video tag in HTML)
```properties
path=your path to video files folder
port=8080
```
and
```html
<video ...>
    <source src="http://localhost:8080/sample.mp4" type="video/mp4">
...
```

