package org.korosoft.jenkins.plugin.rtp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import hudson.Launcher;
import hudson.model.AbstractBuild;
import hudson.model.BuildListener;
import hudson.model.FreeStyleBuild;
import hudson.model.FreeStyleProject;
import hudson.model.ParametersDefinitionProperty;
import hudson.model.StringParameterDefinition;
import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.TestBuilder;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;
import org.korosoft.jenkins.plugin.rtp.pipeline.RichTextPublisherStep;

@WithJenkins
class RichTextPublisherTest {
    private JenkinsRule jenkins;

    @BeforeEach
    void setUp(JenkinsRule rule) {
        jenkins = rule;
    }

    @Test
    void replaceSurvivesConfigRoundtrip() throws Exception {
        FreeStyleProject project = jenkins.createFreeStyleProject();
        RichTextPublisher publisher = new RichTextPublisher("Artifact 1", "", "", "", true, true, true, "HTML", "0");
        publisher.setReplace(true);
        project.getPublishersList().add(publisher);

        jenkins.configRoundtrip(project);

        assertTrue(project.getPublishersList().get(RichTextPublisher.class).isReplace());
    }

    @Test
    void publishTextCannotBeCheckedOverHttp() throws Exception {
        jenkins.createFreeStyleProject("p");
        JenkinsRule.WebClient webClient = jenkins.createWebClient();
        webClient.getOptions().setThrowExceptionOnFailingStatusCode(false);

        for (String descriptor : List.of(RichTextPublisher.class.getName(), RichTextPublisherStep.class.getName())) {
            String url = "job/p/descriptorByName/" + descriptor + "/checkPublishText?value=text";
            assertEquals(404, webClient.goTo(url, null).getWebResponse().getStatusCode());
        }
    }

    @Test
    void buildParametersAreReplaced() throws Exception {
        FreeStyleProject project = jenkins.createFreeStyleProject();
        project.addProperty(new ParametersDefinitionProperty(new StringParameterDefinition("GREETING", "hello")));
        project.getPublishersList().add(publisher("${GREETING} world"));

        FreeStyleBuild build = jenkins.buildAndAssertSuccess(project);

        assertEquals("hello world", richText(build));
    }

    @Test
    void missingFileIsReplacedWithNothing() throws Exception {
        FreeStyleProject project = jenkins.createFreeStyleProject();
        project.getPublishersList().add(publisher("before${FILE:missing.txt}after"));

        FreeStyleBuild build = jenkins.buildAndAssertSuccess(project);

        assertEquals("beforeafter", richText(build));
        jenkins.assertLogContains("RTP: File missing.txt not found in the workspace", build);
    }

    @Test
    void variablesInsideFileContentAreReplaced() throws Exception {
        FreeStyleProject project = jenkins.createFreeStyleProject();
        project.addProperty(new ParametersDefinitionProperty(new StringParameterDefinition("GREETING", "hello")));
        project.getBuildersList().add(new TestBuilder() {
            @Override
            public boolean perform(AbstractBuild<?, ?> build, Launcher launcher, BuildListener listener)
                    throws InterruptedException, IOException {
                build.getWorkspace().child("summary.txt").write("${GREETING} from build ${ENV:BUILD_NUMBER}", "UTF-8");
                return true;
            }
        });
        project.getPublishersList().add(publisher("${FILE:summary.txt}"));

        FreeStyleBuild build = jenkins.buildAndAssertSuccess(project);

        assertEquals("hello from build 1", richText(build));
    }

    private static RichTextPublisher publisher(String stableText) {
        return new RichTextPublisher(stableText, "", "", "", true, true, true, "HTML", "0");
    }

    private static String richText(FreeStyleBuild build) {
        return build.getActions(BuildRichTextAction.class).stream()
                .map(BuildRichTextAction::getRichText)
                .collect(Collectors.joining());
    }
}
