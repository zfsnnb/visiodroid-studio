<?php
declare(strict_types=1);

$root = dirname(__DIR__);
$gradle = file_get_contents($root . '/app/build.gradle.kts') ?: '';
$mainManifest = file_get_contents($root . '/app/src/main/AndroidManifest.xml') ?: '';
$releaseManifestPath = $root . '/app/src/release/AndroidManifest.xml';
$releaseManifest = is_file($releaseManifestPath)
    ? (file_get_contents($releaseManifestPath) ?: '')
    : '';
$proguard = file_get_contents($root . '/app/proguard-rules.pro') ?: '';

$tests = [];
$tests['aar_is_compile_only_and_release_runtime'] = str_contains($gradle, 'compileOnly(fileTree("libs")')
    && str_contains($gradle, 'releaseImplementation(fileTree("libs")')
    && !str_contains($gradle, 'implementation(fileTree("libs")');

$releaseOnlyDependencies = [
    'com.googlecode.android-query:android-query:0.25.9',
    'com.github.bumptech.glide:glide:3.7.0',
    'androidx.legacy:legacy-support-v4:1.0.0',
    'androidx.recyclerview:recyclerview:1.2.0',
    'androidx.multidex:multidex:2.0.1',
    'androidx.cardview:cardview:1.0.0',
    'androidx.constraintlayout:constraintlayout:2.0.4',
];
$tests['vendor_support_maven_dependencies_are_release_only'] = true;
foreach ($releaseOnlyDependencies as $dependency) {
    $tests['vendor_support_maven_dependencies_are_release_only'] =
        $tests['vendor_support_maven_dependencies_are_release_only']
        && str_contains($gradle, 'releaseImplementation("' . $dependency . '")')
        && !str_contains($gradle, 'implementation("' . $dependency . '")');
}

$tests['ad_providers_are_release_only'] = !str_contains($mainManifest, 'com.qq.e.comm.GDTFileProvider')
    && !str_contains($mainManifest, 'com.bytedance.sdk.openadsdk.TTFileProvider')
    && str_contains($releaseManifest, 'com.qq.e.comm.GDTFileProvider')
    && str_contains($releaseManifest, 'com.bytedance.sdk.openadsdk.TTFileProvider');

$tests['duplicate_pangle_authority_provider_is_removed'] =
    str_contains($mainManifest, 'android:name="com.byazt.quv.MainServerManager"')
    && str_contains($mainManifest, 'tools:node="remove"');

$tests['project_proguard_avoids_global_and_obfuscated_wildcards'] =
    !str_contains($proguard, '-dontoptimize')
    && !str_contains($proguard, '-ignorewarnings')
    && !str_contains($proguard, '-keep class a.**');

$failed = 0;
foreach ($tests as $name => $passed) {
    echo ($passed ? 'PASS ' : 'FAIL ') . $name . PHP_EOL;
    if (!$passed) {
        $failed++;
    }
}

exit($failed === 0 ? 0 : 1);
