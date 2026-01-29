public record Range(long start, long end, boolean partial) {

    long length() {
        return end - start + 1;
    }
}
