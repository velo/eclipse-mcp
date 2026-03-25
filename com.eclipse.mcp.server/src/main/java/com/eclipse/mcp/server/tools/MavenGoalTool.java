package com.eclipse.mcp.server.tools;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.debug.core.ILaunch;
import org.eclipse.debug.core.ILaunchConfigurationWorkingCopy;
import org.eclipse.debug.core.ILaunchManager;
import org.eclipse.m2e.core.MavenPlugin;
import org.eclipse.m2e.core.project.IMavenProjectFacade;
import org.eclipse.m2e.core.project.IMavenProjectRegistry;
import org.eclipse.ui.PlatformUI;

public class MavenGoalTool implements Tool {

    @Override
    @SuppressWarnings("unchecked")
    public Object execute(Map<String, Object> arguments) throws Exception {
        String projectName = (String) arguments.get("projectName");
        List<String> goals = (List<String>) arguments.get("goals");

        if (projectName == null || projectName.trim().isEmpty()) {
            throw new IllegalArgumentException("projectName is required");
        }

        if (goals == null || goals.isEmpty()) {
            throw new IllegalArgumentException("goals are required");
        }

        return PlatformUI.getWorkbench().getDisplay().syncCall(() -> {
            try {
                return executeMavenGoals(projectName, goals);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    private Map<String, Object> executeMavenGoals(String projectName, List<String> goals) throws CoreException {
        IProject project = ResourcesPlugin.getWorkspace().getRoot().getProject(projectName);
        if (!project.exists()) {
            throw new IllegalArgumentException("Project not found: " + projectName);
        }
        if (!project.isOpen()) {
            project.open(new NullProgressMonitor());
        }

        IMavenProjectRegistry projectRegistry = MavenPlugin.getMavenProjectRegistry();
        IMavenProjectFacade projectFacade = projectRegistry.getProject(project);

        if (projectFacade == null) {
            throw new IllegalArgumentException("Not a Maven project: " + projectName);
        }

        ILaunchManager launchManager = org.eclipse.debug.core.DebugPlugin.getDefault().getLaunchManager();

        String goalsStr = String.join(" ", goals);
        String configName = "MCP-Maven-" + projectName + "-" + goalsStr.replace(" ", "-");

        ILaunchConfigurationWorkingCopy config = launchManager
            .getLaunchConfigurationType("org.eclipse.m2e.launching.MavenRunConfiguration")
            .newInstance(null, configName);

        config.setAttribute("M2_GOALS", goalsStr);
        config.setAttribute("M2_POM_DIR", project.getLocation().toOSString());
        config.setAttribute("M2_RUNTIME", "EMBEDDED");
        config.setAttribute("M2_SKIP_TESTS", false);

        var savedConfig = config.doSave();
        ILaunch launch = savedConfig.launch(ILaunchManager.RUN_MODE, new NullProgressMonitor());

        Map<String, Object> result = new HashMap<>();
        result.put("status", "launched");
        result.put("projectName", projectName);
        result.put("goals", goals);
        result.put("configurationName", configName);
        result.put("projectPath", project.getLocation().toString());

        if (projectFacade.getMavenProject() != null) {
            result.put("groupId", projectFacade.getMavenProject().getGroupId());
            result.put("artifactId", projectFacade.getMavenProject().getArtifactId());
            result.put("version", projectFacade.getMavenProject().getVersion());
        }

        List<String> launchedProcesses = new ArrayList<>();
        if (launch.getProcesses() != null) {
            for (var process : launch.getProcesses()) {
                launchedProcesses.add(process.getLabel());
            }
        }
        result.put("processes", launchedProcesses);

        return result;
    }
}
