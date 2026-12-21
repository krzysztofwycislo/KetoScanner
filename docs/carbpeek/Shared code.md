---
parent: "[[CarbPeek]]"
order: 4
color: "#ffca28"
---
# Shared code

Built, used by the app and the server.

## The API only grows

Within `/v1` fields are only added. A breaking change becomes `/v2` next to `/v1`, because old app versions stay on phones for months.

- Every answer has a sample JSON file, and the tests check that today's code still reads all of them.

## Technology

Plain Kotlin in `shared/`, without Android or server libraries, ready for Kotlin Multiplatform.

## Later

The rating engine moves here, so the server can rate products too.
