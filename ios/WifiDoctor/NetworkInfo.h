#import <Foundation/Foundation.h>
#import <arpa/inet.h>
#import <resolv.h>

// Read the system resolver list without sending any DNS queries.
static inline NSArray<NSString *> * _Nonnull SystemResolvers(void) {
    struct __res_state state = {0};
    if (res_ninit(&state) != 0) return @[];
    union res_sockaddr_union servers[MAXNS] = {0};
    int count = res_getservers(&state, servers, MAXNS);
    NSMutableArray<NSString *> *result = [NSMutableArray array];
    for (int i = 0; i < count && i < MAXNS; ++i) {
        char text[INET6_ADDRSTRLEN];
        int family = servers[i].sin.sin_family;
        if (family != AF_INET && family != AF_INET6) continue;
        const void *address = family == AF_INET ? (void *)&servers[i].sin.sin_addr : (void *)&servers[i].sin6.sin6_addr;
        if (inet_ntop(family, address, text, sizeof(text))) {
            [result addObject:[NSString stringWithUTF8String:text]];
        }
    }
    res_ndestroy(&state);
    return result;
}
