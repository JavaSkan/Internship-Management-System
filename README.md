# Internship-Management-System
IMS is a platform for internship management created by students for students. It allows easy internship application, progress tracking and many more. 

## Run the F1 frontend preview

With JDK 25, run this command from the project root in PowerShell.

```powershell
.\mvnw.cmd spring-boot:test-run "-Dspring-boot.run.main-class=preview.F1Preview"
```

Open [the local workspace](http://127.0.0.1:8081/) and choose a screen under **Core demo screens**. Use **Sample data**, **Empty**, or **Error** to inspect its states. The preview uses in-memory examples and acknowledges form submissions without saving them. You can also run `preview.F1Preview` from the test source set in IntelliJ.

The proposed MVC routes are listed in [F1Preview.java](src/test/java/preview/F1Preview.java). [PreviewModels.java](src/test/java/preview/PreviewModels.java) contains example model attributes for each view. Feature owners can use these fixtures to align their controllers with the templates.

To run the rendering checks independently of PostgreSQL:

```powershell
.\mvnw.cmd test "-Dtest=F1RenderTest"
```
