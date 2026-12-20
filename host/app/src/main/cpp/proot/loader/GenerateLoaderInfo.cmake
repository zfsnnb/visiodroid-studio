execute_process(
    COMMAND "${READELF_TOOL}" -s "${LOADER_FILE}"
    RESULT_VARIABLE readelf_status
    OUTPUT_VARIABLE symbols
    ERROR_VARIABLE readelf_error
)
if(NOT readelf_status EQUAL 0)
    message(FATAL_ERROR "readelf failed: ${readelf_error}")
endif()

string(REPLACE "\r" "" symbols "${symbols}")
string(REPLACE "\n" ";" symbol_lines "${symbols}")

set(pokedata_addresses "")
set(pokedata_candidates "")
set(start_addresses "")
set(start_candidates "")
foreach(symbol_line IN LISTS symbol_lines)
    string(STRIP "${symbol_line}" symbol_line)
    if(symbol_line MATCHES "^[0-9]+:[ ]+([0-9A-Fa-f]+)[ ]+.*[ ]pokedata_workaround([ ]|$)")
        list(APPEND pokedata_addresses "${CMAKE_MATCH_1}")
        list(APPEND pokedata_candidates "${symbol_line}")
    endif()
    if(symbol_line MATCHES "^[0-9]+:[ ]+([0-9A-Fa-f]+)[ ]+.*[ ]_start([ ]|$)")
        list(APPEND start_addresses "${CMAKE_MATCH_1}")
        list(APPEND start_candidates "${symbol_line}")
    endif()
endforeach()

# llvm-readelf -s may report the same symbol in both .dynsym and .symtab.
# Treat identical addresses as one definition while rejecting real ambiguity.
list(REMOVE_DUPLICATES pokedata_addresses)
list(REMOVE_DUPLICATES start_addresses)
list(LENGTH pokedata_addresses pokedata_count)
list(LENGTH start_addresses start_count)
if(NOT pokedata_count EQUAL 1)
    string(JOIN "\n" pokedata_diagnostic ${pokedata_candidates})
    message(FATAL_ERROR
        "pokedata_workaround must resolve to exactly one address. Candidate lines:\n${pokedata_diagnostic}")
endif()
if(NOT start_count EQUAL 1)
    string(JOIN "\n" start_diagnostic ${start_candidates})
    message(FATAL_ERROR
        "_start must resolve to exactly one address. Candidate lines:\n${start_diagnostic}")
endif()

list(GET pokedata_addresses 0 pokedata_address)
list(GET start_addresses 0 start_address)
if(NOT pokedata_address MATCHES "^[0-9A-Fa-f]+$" OR NOT start_address MATCHES "^[0-9A-Fa-f]+$")
    message(FATAL_ERROR "loader symbol address is not hexadecimal")
endif()
math(EXPR loader_offset "0x${pokedata_address} - 0x${start_address}")
if(loader_offset LESS 0)
    message(FATAL_ERROR "pokedata_workaround address precedes _start")
endif()

file(WRITE "${OUTPUT_FILE}"
    "#include <unistd.h>\n#include \"arch.h\"\n#ifdef HAS_POKEDATA_WORKAROUND\nconst ssize_t offset_to_pokedata_workaround = (ssize_t)${loader_offset};\n#endif\n"
)
