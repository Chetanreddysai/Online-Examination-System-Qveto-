@echo off
title Qveto Online Examination System (Desktop Swing Fallback)
cd /d "%~dp0"

if not exist bin mkdir bin
javac -encoding UTF-8 -d bin ^
    src/main/java/com/qveto/exam/model/*.java ^
    src/main/java/com/qveto/exam/util/*.java ^
    src/main/java/com/qveto/exam/validation/*.java ^
    src/main/java/com/qveto/exam/dao/*.java ^
    src/main/java/com/qveto/exam/service/*.java ^
    src/main/java/com/qveto/exam/ui/*.java ^
    src/main/java/com/qveto/exam/web/*.java ^
    src/main/java/com/qveto/exam/Main.java

set "CP=bin;src/main/resources"
if exist "%USERPROFILE%\.m2\repository\com\mysql\mysql-connector-j\8.3.0\mysql-connector-j-8.3.0.jar" (
    set "CP=bin;src/main/resources;%USERPROFILE%\.m2\repository\com\mysql\mysql-connector-j\8.3.0\mysql-connector-j-8.3.0.jar"
)
java -cp "%CP%" com.qveto.exam.Main --desktop
