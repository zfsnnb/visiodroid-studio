/* SPDX-License-Identifier: GPL-2.0-or-later
 *
 * Derived from PRoot loader/assembly.S at Xed revision
 * 03d549b2ed6ee3eb22c460b469e8ab84aac4b886.
 *
 * AndroidIDE's Clang driver cannot create temporary files while compiling
 * preprocessed assembly from shared storage. Keep the AArch64 loader stub in
 * a C translation unit so it uses the regular C compilation pipeline.
 */
#if defined(__aarch64__)
__asm__(
    ".text\n"
    ".globl pokedata_workaround\n"
    ".type pokedata_workaround, %function\n"
    "pokedata_workaround:\n"
    "str x1, [x2]\n"
    ".word 0xf7f0a000\n"
    ".size pokedata_workaround, .-pokedata_workaround\n"
);
#endif
