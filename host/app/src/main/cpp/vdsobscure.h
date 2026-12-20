/*
 * VDS compile-time string obfuscation helpers.
 * UTF-8 source; all transformations are constexpr and require C++11.
 */
#ifndef VDS_OBSCURE_H
#define VDS_OBSCURE_H

#include <cstddef>
#include <cstdint>

namespace vdsobs {

inline constexpr uint32_t fnv1a32(const char* s, size_t n) {
    uint32_t h = 0x811c9dc5u;
    for (size_t i = 0; i < n; ++i) {
        h ^= static_cast<uint8_t>(s[i]);
        h *= 0x01000193u;
    }
    return h;
}

template <size_t N>
inline constexpr uint32_t fnv1a32(const char (&s)[N]) {
    return fnv1a32(s, N - 1u);
}

template <size_t N>
inline constexpr uint32_t fnv1a32Prefix(const char (&s)[N], size_t n) {
    return fnv1a32(s, n < (N - 1u) ? n : (N - 1u));
}

template <uint32_t Seed>
struct Perm {
    static constexpr uint32_t step(uint32_t x) {
        x ^= x << 13;
        x ^= x >> 17;
        x ^= x << 5;
        x *= 0x2545F491u;
        x ^= Seed;
        x ^= x >> 16;
        x *= 0x85EBCA6Bu;
        return x;
    }
    static constexpr uint8_t at(size_t i, size_t len) {
        return static_cast<uint8_t>(step(static_cast<uint32_t>(i) + static_cast<uint32_t>(len) * 0x9E3779B1u) & 0xFFu);
    }
    static constexpr uint8_t atB(size_t i, size_t len) {
        return static_cast<uint8_t>(step(static_cast<uint32_t>(i) * 0x85EBCA6Bu + static_cast<uint32_t>(len) * 0xC2B2AE35u) & 0xFFu);
    }
    static constexpr uint8_t seedByte(size_t i) {
        return static_cast<uint8_t>(Seed >> ((i % 4u) * 8u));
    }
    static constexpr uint8_t maskByte(size_t i, size_t len) {
        return static_cast<uint8_t>(((Seed ^ (static_cast<uint32_t>(i) * 0x27D4EB2Fu)) >> ((i % 3u) * 8u)) ^ atB(i, len));
    }
};

template <size_t N, uint32_t Seed>
struct ObfData {
    char data[N];

    constexpr ObfData(const char (&s)[N]) : data{} {
        for (size_t i = 0; i < N; ++i) {
            uint8_t c = static_cast<uint8_t>(s[i]);
            c = static_cast<uint8_t>(c ^ Perm<Seed>::seedByte(i));
            c = static_cast<uint8_t>(c + Perm<Seed>::at(i, N));
            c = static_cast<uint8_t>(c ^ Perm<Seed>::atB(i, N));
            c = static_cast<uint8_t>(c ^ Perm<Seed>::maskByte(i, N));
            data[i] = static_cast<char>(c);
        }
    }

    void reveal(char* out) const {
        for (size_t i = 0; i < N; ++i) {
            uint8_t c = static_cast<uint8_t>(data[i]);
            c = static_cast<uint8_t>(c ^ Perm<Seed>::maskByte(i, N));
            c = static_cast<uint8_t>(c ^ Perm<Seed>::atB(i, N));
            c = static_cast<uint8_t>(c - Perm<Seed>::at(i, N));
            c = static_cast<uint8_t>(c ^ Perm<Seed>::seedByte(i));
            out[i] = static_cast<char>(c);
        }
    }
};

inline void vds_clear(void* p, size_t n) {
    volatile uint8_t* v = static_cast<volatile uint8_t*>(p);
    while (n--) *v++ = 0;
}

} // namespace vdsobs

#define VDS_OBF(seedExpr, literal) \
    ([]() -> const char* { \
        constexpr uint32_t _seed = static_cast<uint32_t>(seedExpr); \
        static constexpr ::vdsobs::ObfData<sizeof(literal), _seed> _v{literal}; \
        thread_local char _buf[sizeof(literal)]; \
        _v.reveal(_buf); \
        return _buf; \
    }())

#define VDS_OBF_BUF(seedExpr, literal, buf) \
    do { \
        constexpr uint32_t _seed = static_cast<uint32_t>(seedExpr); \
        static constexpr ::vdsobs::ObfData<sizeof(literal), _seed> _v{literal}; \
        _v.reveal((buf)); \
    } while (0)

#define VDS_SOBF(literal) \
    VDS_OBF(::vdsobs::fnv1a32(literal) ^ ::vdsobs::fnv1a32Prefix(literal, ::vdsobs::fnv1a32(literal) & 7u), literal)
#define VDS_SOBF_BUF(literal, buf) \
    VDS_OBF_BUF(::vdsobs::fnv1a32(literal) ^ ::vdsobs::fnv1a32Prefix(literal, ::vdsobs::fnv1a32(literal) & 7u), literal, buf)

#endif // VDS_OBSCURE_H
