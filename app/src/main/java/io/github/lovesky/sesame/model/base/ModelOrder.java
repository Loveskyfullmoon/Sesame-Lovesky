package io.github.lovesky.sesame.model.base;

import java.util.ArrayList;
import java.util.List;

import io.github.lovesky.sesame.data.Model;
import io.github.lovesky.sesame.model.extensions.ExtensionsHandle;
import io.github.lovesky.sesame.model.normal.base.BaseModel;
import io.github.lovesky.sesame.model.task.ancientTree.AncientTree;
import io.github.lovesky.sesame.model.task.antAnimalGuess.AntAnimalGuess;
import io.github.lovesky.sesame.model.task.antDodo.AntDodo;
import io.github.lovesky.sesame.model.task.antFarm.AntFarm;
import io.github.lovesky.sesame.model.task.antForest.AntForestV2;
import io.github.lovesky.sesame.model.task.friend.FriendAddModel;
import io.github.lovesky.sesame.model.task.friend.FriendCleanupModel;
import io.github.lovesky.sesame.model.task.friend.FriendManageModel;
import io.github.lovesky.sesame.model.task.antMember.AntMember;
import io.github.lovesky.sesame.model.task.antOcean.AntOcean;
import io.github.lovesky.sesame.model.task.antOrchard.AntOrchard;
import io.github.lovesky.sesame.model.task.antSports.AntSports;
import io.github.lovesky.sesame.model.task.sesameDog.SesameDog;
import io.github.lovesky.sesame.model.task.sesameSports.SesameSports;
import io.github.lovesky.sesame.model.task.antStall.AntStall;
import io.github.lovesky.sesame.model.task.consumeGold.ConsumeGold;
import io.github.lovesky.sesame.model.task.greenFinance.GreenFinance;
import io.github.lovesky.sesame.model.task.localTheme.LocalTheme;
import io.github.lovesky.sesame.model.task.manual.ManualTaskModel;
import io.github.lovesky.sesame.model.task.videoRewards.VideoRewards;
import io.github.lovesky.sesame.model.task.dayDaySave.DayDaySave;
import io.github.lovesky.sesame.model.task.dailyCash.DailyCash;
import io.github.lovesky.sesame.model.task.promoprodRewards.PromoprodRewards;
import io.github.lovesky.sesame.model.task.goldenbeans.goldenbeans;
import io.github.lovesky.sesame.model.task.protectEcology.ProtectEcology;
import io.github.lovesky.sesame.model.task.plantingFlowers.PlantingFlowers;
import io.github.lovesky.sesame.model.task.sesameTree.SesameTree;
import io.github.lovesky.sesame.model.task.other.OtherTask;
import lombok.Getter;

public class ModelOrder {

    @Getter
    private static final List<Class<? extends Model>> clazzList = new ArrayList<>();

    static {
        clazzList.add(BaseModel.class);
        clazzList.add(AntForestV2.class);
        clazzList.add(FriendCleanupModel.class);
        clazzList.add(FriendManageModel.class);
        clazzList.add(FriendAddModel.class);
        clazzList.add(AntFarm.class);
        clazzList.add(AntStall.class);
        clazzList.add(AntOrchard.class);
        clazzList.add(ProtectEcology.class);
        clazzList.add(AncientTree.class);
        clazzList.add(AntAnimalGuess.class);
        clazzList.add(AntDodo.class);
        clazzList.add(AntOcean.class);
        clazzList.add(AntSports.class);
        clazzList.add(SesameDog.class);
        clazzList.add(SesameSports.class);
        clazzList.add(AntMember.class);
        clazzList.add(ConsumeGold.class);
        clazzList.add(GreenFinance.class);
        clazzList.add(LocalTheme.class);
        clazzList.add(VideoRewards.class);
        clazzList.add(DayDaySave.class);
        clazzList.add(DailyCash.class);
        clazzList.add(PromoprodRewards.class);
        clazzList.add(goldenbeans.class);
        clazzList.add(PlantingFlowers.class);
        clazzList.add(SesameTree.class);
        clazzList.add(OtherTask.class);
        // 手动任务固定放在其他分组最下方（默认关闭时折叠，仅保留模块开关）
        clazzList.add(ManualTaskModel.class);

        ExtensionsHandle.handleAlphaRequest("ModelOrder", "addExtensionsClass", clazzList);
    }
}
